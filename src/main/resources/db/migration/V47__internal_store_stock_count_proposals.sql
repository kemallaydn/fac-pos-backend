-- POS-ARCH-003 B1.10. Historical *unverified* store physical-count proposals.
-- This is not a stock ledger/balance, adjustment, reservation or sellable availability.
-- Every observation references an INTERNAL merchant product and PROPOSED unit.
-- No current quantity, provider, price, tax, checkout or payment authority is granted.
CREATE TABLE pos_internal_stock_count_proposals (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  product_id uuid NOT NULL,
  unit_proposal_id uuid NOT NULL,
  quantity_atoms bigint NOT NULL,
  observed_by uuid NOT NULL,
  status varchar(24) NOT NULL DEFAULT 'PROPOSED_UNVERIFIED',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_internal_stock_count_store
    FOREIGN KEY (merchant_id, store_id) REFERENCES pos_stores(merchant_id, id),
  CONSTRAINT fk_internal_stock_count_product
    FOREIGN KEY (merchant_id, product_id)
    REFERENCES pos_internal_catalog_products(merchant_id, id),
  CONSTRAINT fk_internal_stock_count_unit
    FOREIGN KEY (merchant_id, unit_proposal_id)
    REFERENCES pos_internal_unit_definition_proposals(merchant_id, id),
  CONSTRAINT fk_internal_stock_count_observer
    FOREIGN KEY (merchant_id, observed_by)
    REFERENCES pos_merchant_memberships(merchant_id, user_id),
  CONSTRAINT ck_internal_stock_count_quantity
    CHECK (quantity_atoms BETWEEN 0 AND 1000000000000),
  CONSTRAINT ck_internal_stock_count_state
    CHECK (status = 'PROPOSED_UNVERIFIED')
);

-- Read only proposals within the authorized store, newest first.
CREATE INDEX idx_internal_stock_count_store_history
  ON pos_internal_stock_count_proposals
  (merchant_id, store_id, created_at DESC, id DESC);
-- No trigger/process sums rows into live stock; revisions are new observations.
