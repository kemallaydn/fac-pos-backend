-- POS-ARCH-003 B1.36. SOURCE / SIMULATION ONLY, NOT AUTHORIZED STOCK.
-- DO NOT grant production app write privileges or wire to POS checkout.
-- This follows V56's empty, unverified balance and admission receipts.

CREATE TABLE pos_internal_stock_hold_candidate_states (
  hold_id uuid PRIMARY KEY REFERENCES pos_internal_stock_hold_candidate_receipts(hold_id),
  original_atoms bigint NOT NULL,
  remaining_atoms bigint NOT NULL,
  released_atoms bigint NOT NULL DEFAULT 0,
  fulfilled_atoms bigint NOT NULL DEFAULT 0,
  hold_version bigint NOT NULL DEFAULT 0,
  authority varchar(32) NOT NULL DEFAULT 'SIMULATION_ONLY_UNVERIFIED',
  CONSTRAINT ck_stock_candidate_hold_conservation CHECK (
    original_atoms BETWEEN 1 AND 1000000000000
    AND remaining_atoms BETWEEN 0 AND original_atoms
    AND released_atoms BETWEEN 0 AND original_atoms
    AND fulfilled_atoms BETWEEN 0 AND original_atoms
    AND remaining_atoms + released_atoms + fulfilled_atoms = original_atoms
    AND hold_version BETWEEN 0 AND 1000000000000
  ),
  CONSTRAINT ck_stock_candidate_hold_unverified
    CHECK (authority = 'SIMULATION_ONLY_UNVERIFIED')
);

-- In older simulation-only databases, restore states for the V56 HELD
-- admissions. There was no V56 RELEASE or FULFILL, so remaining=original.
INSERT INTO pos_internal_stock_hold_candidate_states
    (hold_id, original_atoms, remaining_atoms)
SELECT hold_id, requested_atoms, requested_atoms
FROM pos_internal_stock_hold_candidate_receipts
WHERE outcome = 'HELD';

-- A successful admission's PENDING -> HELD is completed in the same JDBC
-- transaction as reserved_atoms += quantity. Materialize its one hold state
-- in that transaction, preserving V56's immutable final admission receipt.
CREATE FUNCTION pos_stock_candidate_hold_open_after_admit()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF OLD.outcome = 'PENDING' AND NEW.outcome = 'HELD' THEN
    INSERT INTO pos_internal_stock_hold_candidate_states
      (hold_id, original_atoms, remaining_atoms)
    VALUES (NEW.hold_id, NEW.requested_atoms, NEW.requested_atoms);
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER trg_stock_candidate_hold_open
AFTER UPDATE OF outcome ON pos_internal_stock_hold_candidate_receipts
FOR EACH ROW
EXECUTE FUNCTION pos_stock_candidate_hold_open_after_admit();

-- One immutable successful-settlement receipt per idempotency key.
-- Different event ids may settle different parts of the SAME hold, but each
-- request id can be applied only once. PENDING is transient within a
-- transaction and MUST NOT be a committed external payment result.
CREATE TABLE pos_internal_stock_hold_candidate_settlements (
  request_id uuid PRIMARY KEY,
  hold_id uuid NOT NULL REFERENCES pos_internal_stock_hold_candidate_states(hold_id),
  action varchar(12) NOT NULL,
  requested_atoms bigint NOT NULL,
  expected_hold_version bigint NOT NULL,
  result_hold_version bigint,
  outcome varchar(12) NOT NULL DEFAULT 'PENDING',
  created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
  authority varchar(32) NOT NULL DEFAULT 'SIMULATION_ONLY_UNVERIFIED',
  CONSTRAINT ck_stock_candidate_settlement_action
    CHECK (action IN ('RELEASE', 'FULFILL')),
  CONSTRAINT ck_stock_candidate_settlement_atoms
    CHECK (requested_atoms BETWEEN 1 AND 1000000000000),
  CONSTRAINT ck_stock_candidate_settlement_versions CHECK (
    expected_hold_version BETWEEN 0 AND 1000000000000
    AND (result_hold_version IS NULL OR
         result_hold_version BETWEEN 1 AND 1000000000000)
  ),
  CONSTRAINT ck_stock_candidate_settlement_outcome CHECK (
    (outcome = 'PENDING' AND result_hold_version IS NULL)
    OR (outcome = 'APPLIED'
        AND result_hold_version IS NOT NULL
        AND result_hold_version = expected_hold_version + 1)
  ),
  CONSTRAINT ck_stock_candidate_settlement_unverified
    CHECK (authority = 'SIMULATION_ONLY_UNVERIFIED')
);

CREATE INDEX idx_stock_candidate_settlements_by_hold
  ON pos_internal_stock_hold_candidate_settlements
  (hold_id, created_at DESC, request_id);

-- Prevent deletion or mutation of committed APPLIED results through another
-- test writer. The JDBC helper may finalize ONLY PENDING -> APPLIED with
-- strictly unchanged request data. No business/payment authority is implied.
CREATE FUNCTION pos_stock_candidate_settlement_finality()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'candidate settlement receipt deletion denied';
  END IF;
  -- A CHECK constraint alone permits a forged APPLIED insert when a caller
  -- supplies a mathematically consistent result version. Only the original
  -- PENDING receipt can be created; one permitted UPDATE finalizes it.
  IF TG_OP = 'INSERT' THEN
    IF NEW.outcome IS DISTINCT FROM 'PENDING'
        OR NEW.result_hold_version IS NOT NULL THEN
      RAISE EXCEPTION 'candidate settlement receipt must begin PENDING';
    END IF;
    RETURN NEW;
  END IF;
  IF OLD.outcome <> 'PENDING'
      OR NEW.outcome <> 'APPLIED'
      OR NEW.result_hold_version IS NULL
      OR NEW.result_hold_version <> OLD.expected_hold_version + 1
      OR NEW.request_id IS DISTINCT FROM OLD.request_id
      OR NEW.hold_id IS DISTINCT FROM OLD.hold_id
      OR NEW.action IS DISTINCT FROM OLD.action
      OR NEW.requested_atoms IS DISTINCT FROM OLD.requested_atoms
      OR NEW.expected_hold_version IS DISTINCT FROM OLD.expected_hold_version
      OR NEW.created_at IS DISTINCT FROM OLD.created_at
      OR NEW.authority IS DISTINCT FROM OLD.authority THEN
    RAISE EXCEPTION 'candidate settlement receipt mutation denied';
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER trg_stock_candidate_settlement_finality
BEFORE INSERT OR UPDATE OR DELETE ON pos_internal_stock_hold_candidate_settlements
FOR EACH ROW
EXECUTE FUNCTION pos_stock_candidate_settlement_finality();

-- No app bean, HTTP endpoint, production stock bootstrap, balance publication,
-- payment-reconciliation grant, automatic TTL release or fiscal privilege.
