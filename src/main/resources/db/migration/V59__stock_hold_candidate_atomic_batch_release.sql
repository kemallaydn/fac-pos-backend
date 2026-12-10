-- LEG-034 B1.38: Explicit whole-basket candidate RELEASE proof only.
-- SIMULATION_ONLY_UNVERIFIED; NO live stock, checkout, auto-expiry or payment UNKNOWN recovery.
CREATE TABLE pos_internal_stock_hold_candidate_batch_releases (
  request_id uuid PRIMARY KEY,
  batch_id uuid NOT NULL UNIQUE REFERENCES pos_internal_stock_hold_candidate_batches(batch_id),
  line_count smallint NOT NULL CHECK (line_count BETWEEN 1 AND 16),
  outcome varchar(16) NOT NULL DEFAULT 'PENDING' CHECK (outcome IN ('PENDING','RELEASED')),
  authority varchar(32) NOT NULL DEFAULT 'SIMULATION_ONLY_UNVERIFIED'
    CHECK (authority='SIMULATION_ONLY_UNVERIFIED'),
  created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE pos_internal_stock_hold_candidate_batch_release_lines (
  request_id uuid NOT NULL REFERENCES pos_internal_stock_hold_candidate_batch_releases(request_id),
  line_number smallint NOT NULL CHECK (line_number BETWEEN 1 AND 16),
  hold_id uuid NOT NULL UNIQUE REFERENCES pos_internal_stock_hold_candidate_states(hold_id),
  settlement_request_id uuid NOT NULL UNIQUE REFERENCES pos_internal_stock_hold_candidate_settlements(request_id),
  PRIMARY KEY (request_id, line_number)
);

CREATE FUNCTION pos_candidate_batch_release_line_guard()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE parent_status varchar(16);
BEGIN
  IF TG_OP <> 'INSERT' THEN
    RAISE EXCEPTION 'candidate batch release line immutable';
  END IF;
  SELECT outcome INTO parent_status FROM pos_internal_stock_hold_candidate_batch_releases
  WHERE request_id=NEW.request_id FOR UPDATE;
  IF parent_status IS DISTINCT FROM 'PENDING' THEN
    RAISE EXCEPTION 'cannot append candidate release line to final batch';
  END IF;
  RETURN NEW;
END; $$;
CREATE TRIGGER trg_candidate_batch_release_line_guard
BEFORE INSERT OR UPDATE OR DELETE ON pos_internal_stock_hold_candidate_batch_release_lines
FOR EACH ROW EXECUTE FUNCTION pos_candidate_batch_release_line_guard();

CREATE FUNCTION pos_candidate_batch_release_finality()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE matching_lines bigint;
DECLARE source_lines bigint;
BEGIN
  IF TG_OP='DELETE' THEN
    RAISE EXCEPTION 'candidate batch release deletion denied';
  END IF;
  IF TG_OP='INSERT' THEN
    IF NEW.outcome IS DISTINCT FROM 'PENDING' THEN
      RAISE EXCEPTION 'candidate batch release must begin pending';
    END IF;
    RETURN NEW;
  END IF;
  IF OLD.outcome IS DISTINCT FROM 'PENDING'
      OR NEW.outcome IS DISTINCT FROM 'RELEASED'
      OR NEW.request_id IS DISTINCT FROM OLD.request_id
      OR NEW.batch_id IS DISTINCT FROM OLD.batch_id
      OR NEW.line_count IS DISTINCT FROM OLD.line_count
      OR NEW.authority IS DISTINCT FROM OLD.authority
      OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
    RAISE EXCEPTION 'candidate batch release immutable';
  END IF;
  SELECT count(*) INTO source_lines FROM pos_internal_stock_hold_candidate_batch_lines
  WHERE batch_id=OLD.batch_id;
  SELECT count(*) INTO matching_lines
  FROM pos_internal_stock_hold_candidate_batch_lines b
  JOIN pos_internal_stock_hold_candidate_batch_release_lines l
    ON l.line_number=b.line_number AND l.hold_id=b.hold_id
      AND l.request_id=OLD.request_id
  JOIN pos_internal_stock_hold_candidate_settlements s
    ON s.request_id=l.settlement_request_id
      AND s.hold_id=b.hold_id
      AND s.action='RELEASE'
      AND s.requested_atoms=b.requested_atoms
      AND s.expected_hold_version=0
      AND s.result_hold_version=1
      AND s.outcome='APPLIED'
  JOIN pos_internal_stock_hold_candidate_states h
    ON h.hold_id=b.hold_id
      AND h.original_atoms=b.requested_atoms
      AND h.remaining_atoms=0
      AND h.released_atoms=b.requested_atoms
      AND h.fulfilled_atoms=0
      AND h.hold_version=1
  WHERE b.batch_id=OLD.batch_id;
  IF source_lines <> OLD.line_count OR matching_lines <> source_lines
      OR (SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_release_lines
          WHERE request_id=OLD.request_id) <> source_lines
      OR (SELECT outcome FROM pos_internal_stock_hold_candidate_batches
          WHERE batch_id=OLD.batch_id) IS DISTINCT FROM 'HELD' THEN
    RAISE EXCEPTION 'candidate batch release missing exact full-line evidence';
  END IF;
  RETURN NEW;
END; $$;
CREATE TRIGGER trg_candidate_batch_release_finality
BEFORE INSERT OR UPDATE OR DELETE ON pos_internal_stock_hold_candidate_batch_releases
FOR EACH ROW EXECUTE FUNCTION pos_candidate_batch_release_finality();

-- No application runtime INSERT/UPDATE/DELETE grants. Production stays OFF.
