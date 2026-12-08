-- POS-ARCH-003 B1.31: UNVERIFIED inventory movement *candidate evidence*.
-- This is NOT an inventory journal, balance, reservation, approval or sale authority.
-- There is no Spring writer, stock projection, operator command or runtime write grant.
CREATE TABLE pos_internal_stock_candidate_events (
  request_id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  product_id uuid NOT NULL,
  unit_proposal_id uuid NOT NULL,
  candidate_version bigint NOT NULL,
  kind varchar(24) NOT NULL,
  quantity_atoms bigint NOT NULL,
  status varchar(32) NOT NULL DEFAULT 'SIMULATION_ONLY_UNVERIFIED',
  recorded_at timestamptz NOT NULL,
  CONSTRAINT fk_stock_candidate_store FOREIGN KEY (merchant_id, store_id)
    REFERENCES pos_stores(merchant_id, id),
  CONSTRAINT fk_stock_candidate_product FOREIGN KEY (merchant_id, product_id)
    REFERENCES pos_internal_catalog_products(merchant_id, id),
  CONSTRAINT fk_stock_candidate_unit FOREIGN KEY (merchant_id, unit_proposal_id)
    REFERENCES pos_internal_unit_definition_proposals(merchant_id, id),
  CONSTRAINT ck_stock_candidate_version CHECK (candidate_version BETWEEN 1 AND 1000000000000),
  CONSTRAINT ck_stock_candidate_kind CHECK (
    kind IN ('RECEIVE', 'DISPATCH', 'RESERVE', 'RELEASE', 'FULFILL_RESERVED')),
  CONSTRAINT ck_stock_candidate_quantity CHECK (quantity_atoms BETWEEN 1 AND 1000000000000),
  CONSTRAINT ck_stock_candidate_status CHECK (status = 'SIMULATION_ONLY_UNVERIFIED'),
  CONSTRAINT uk_stock_candidate_version UNIQUE (
    merchant_id, store_id, product_id, unit_proposal_id, candidate_version)
);
CREATE INDEX idx_stock_candidate_scoped_history ON pos_internal_stock_candidate_events
  (merchant_id, store_id, product_id, unit_proposal_id, candidate_version DESC);

CREATE FUNCTION pos_reject_stock_candidate_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'Unverified stock candidate evidence is immutable'
    USING ERRCODE = '23514';
END;
$$;
CREATE TRIGGER trg_stock_candidate_immutable
  BEFORE UPDATE OR DELETE ON pos_internal_stock_candidate_events
  FOR EACH ROW EXECUTE FUNCTION pos_reject_stock_candidate_mutation();
CREATE TRIGGER trg_stock_candidate_no_truncate
  BEFORE TRUNCATE ON pos_internal_stock_candidate_events
  FOR EACH STATEMENT EXECUTE FUNCTION pos_reject_stock_candidate_mutation();

-- Even the migration owner can only INSERT hypothetical evidence.
-- No application-role INSERT/UPDATE/DELETE/SELECT grant is added by this migration.
-- No aggregate makes this table sellable stock. Every row is unverified evidence.
