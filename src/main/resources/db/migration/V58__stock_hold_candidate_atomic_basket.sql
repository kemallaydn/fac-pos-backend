-- LEG-034 / POS-ARCH-003 B1.37: SIMULATION_ONLY_UNVERIFIED basket
-- stock holds, not actual available inventory or sale authorization.
-- All balances are test-fixture-only V56 candidates. No app DML grant,
-- production bean/API, quote, checkout or provider mutation is introduced.

CREATE TABLE pos_internal_stock_hold_candidate_batches (
  request_id uuid PRIMARY KEY,
  batch_id uuid NOT NULL UNIQUE,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  line_count smallint NOT NULL,
  outcome varchar(16) NOT NULL DEFAULT 'PENDING',
  authority varchar(32) NOT NULL DEFAULT 'SIMULATION_ONLY_UNVERIFIED',
  created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_stock_batch_scope UNIQUE (batch_id, merchant_id, store_id),
  CONSTRAINT fk_stock_batch_store
    FOREIGN KEY (merchant_id, store_id) REFERENCES pos_stores (merchant_id, id),
  CONSTRAINT ck_stock_batch_line_count CHECK (line_count BETWEEN 1 AND 16),
  CONSTRAINT ck_stock_batch_outcome
    CHECK (outcome IN ('PENDING', 'HELD', 'INSUFFICIENT')),
  CONSTRAINT ck_stock_batch_unverified
    CHECK (authority = 'SIMULATION_ONLY_UNVERIFIED')
);

-- The unverified proposed line snapshot is durable EVEN when admission
-- fails, so a delayed identical retry returns the original denial.
-- Each scope occurs at most once in a candidate basket: the caller must
-- aggregate duplicate product/unit rows before admission, not double hold.
CREATE TABLE pos_internal_stock_hold_candidate_batch_lines (
  batch_id uuid NOT NULL,
  line_number smallint NOT NULL,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  product_id uuid NOT NULL,
  unit_id uuid NOT NULL,
  hold_id uuid NOT NULL UNIQUE,
  admission_request_id uuid NOT NULL UNIQUE,
  requested_atoms bigint NOT NULL,
  authority varchar(32) NOT NULL DEFAULT 'SIMULATION_ONLY_UNVERIFIED',
  PRIMARY KEY (batch_id, line_number),
  CONSTRAINT uk_stock_batch_line_scope
    UNIQUE (batch_id, product_id, unit_id),
  CONSTRAINT fk_stock_batch_line_header
    FOREIGN KEY (batch_id, merchant_id, store_id)
    REFERENCES pos_internal_stock_hold_candidate_batches
      (batch_id, merchant_id, store_id),
  CONSTRAINT fk_stock_batch_line_product
    FOREIGN KEY (merchant_id, product_id)
    REFERENCES pos_internal_catalog_products (merchant_id, id),
  CONSTRAINT ck_stock_batch_line_index
    CHECK (line_number BETWEEN 1 AND 16),
  CONSTRAINT ck_stock_batch_line_atoms
    CHECK (requested_atoms BETWEEN 1 AND 1000000000000),
  CONSTRAINT ck_stock_batch_line_unverified
    CHECK (authority = 'SIMULATION_ONLY_UNVERIFIED')
);

-- Only PENDING batch rows may accept new immutable line specifications.
-- The parent lock also orders concurrent writes under the same batch.
CREATE FUNCTION pos_candidate_batch_line_finality()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  parent_outcome varchar(16);
BEGIN
  IF TG_OP <> 'INSERT' THEN
    RAISE EXCEPTION 'candidate basket line mutation denied';
  END IF;
  SELECT outcome INTO parent_outcome
  FROM pos_internal_stock_hold_candidate_batches
  WHERE batch_id = NEW.batch_id
    AND merchant_id = NEW.merchant_id
    AND store_id = NEW.store_id
  FOR UPDATE;
  IF parent_outcome IS DISTINCT FROM 'PENDING' THEN
    RAISE EXCEPTION 'candidate basket cannot append to a final batch';
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER trg_stock_batch_line_finality
BEFORE INSERT OR UPDATE OR DELETE
ON pos_internal_stock_hold_candidate_batch_lines
FOR EACH ROW
EXECUTE FUNCTION pos_candidate_batch_line_finality();

-- An admitted basket MUST have all lines' V56 final HELD receipts,
-- including their exact scope/hold/quantity and V57 hold states.
-- A denied basket MUST NOT leave even one matching V56 receipt.
CREATE FUNCTION pos_candidate_batch_finality()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  spec_count bigint;
  applied_count bigint;
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'candidate basket deletion denied';
  END IF;
  IF TG_OP = 'INSERT' THEN
    IF NEW.outcome IS DISTINCT FROM 'PENDING' THEN
      RAISE EXCEPTION 'candidate basket must begin PENDING';
    END IF;
    RETURN NEW;
  END IF;
  IF OLD.outcome IS DISTINCT FROM 'PENDING'
      OR NEW.outcome NOT IN ('HELD', 'INSUFFICIENT')
      OR NEW.request_id IS DISTINCT FROM OLD.request_id
      OR NEW.batch_id IS DISTINCT FROM OLD.batch_id
      OR NEW.merchant_id IS DISTINCT FROM OLD.merchant_id
      OR NEW.store_id IS DISTINCT FROM OLD.store_id
      OR NEW.line_count IS DISTINCT FROM OLD.line_count
      OR NEW.created_at IS DISTINCT FROM OLD.created_at
      OR NEW.authority IS DISTINCT FROM OLD.authority THEN
    RAISE EXCEPTION 'candidate basket immutable outcome denied';
  END IF;
  SELECT count(*) INTO spec_count
  FROM pos_internal_stock_hold_candidate_batch_lines
  WHERE batch_id = OLD.batch_id;
  IF spec_count <> OLD.line_count THEN
    RAISE EXCEPTION 'candidate basket incomplete immutable line list';
  END IF;
  SELECT count(*) INTO applied_count
  FROM pos_internal_stock_hold_candidate_batch_lines l
  JOIN pos_internal_stock_hold_candidate_receipts a
    ON a.request_id = l.admission_request_id
    AND a.hold_id = l.hold_id
    AND a.merchant_id = l.merchant_id
    AND a.store_id = l.store_id
    AND a.product_id = l.product_id
    AND a.unit_id = l.unit_id
    AND a.requested_atoms = l.requested_atoms
    AND a.outcome = 'HELD'
  JOIN pos_internal_stock_hold_candidate_states s
    ON s.hold_id = l.hold_id
    AND s.original_atoms = l.requested_atoms
  WHERE l.batch_id = OLD.batch_id;
  IF (NEW.outcome = 'HELD' AND applied_count <> spec_count)
     OR (NEW.outcome = 'INSUFFICIENT' AND applied_count <> 0) THEN
    RAISE EXCEPTION 'candidate basket partial or forged stock admission';
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER trg_stock_batch_finality
BEFORE INSERT OR UPDATE OR DELETE
ON pos_internal_stock_hold_candidate_batches
FOR EACH ROW
EXECUTE FUNCTION pos_candidate_batch_finality();

CREATE INDEX idx_stock_batch_lines_hold
ON pos_internal_stock_hold_candidate_batch_lines (hold_id);

-- Nothing seeds on-hand stock, creates payment authority, or authorizes
-- release on uncertain/UNKNOWN processor outcomes.
