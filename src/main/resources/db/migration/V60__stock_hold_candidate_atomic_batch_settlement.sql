-- LEG-034 B1.40. Extend dormant candidate release receipt into a shared
-- RELEASE/FULFILL namespace. Historical table names and V59 data remain intact.
-- No live checkout authority, payment decision, production DML grant or bean.
ALTER TABLE pos_internal_stock_hold_candidate_batch_releases
  ADD COLUMN action varchar(12) NOT NULL DEFAULT 'RELEASE'
    CHECK (action IN ('RELEASE','FULFILL'));

ALTER TABLE pos_internal_stock_hold_candidate_batch_releases
  DROP CONSTRAINT pos_internal_stock_hold_candidate_batch_releases_outcome_check,
  ADD CONSTRAINT ck_candidate_batch_settlement_outcome
    CHECK (outcome='PENDING'
      OR (action='RELEASE' AND outcome='RELEASED')
      OR (action='FULFILL' AND outcome='FULFILLED'));

-- Both actions use the same unique request_id and batch_id, and the same
-- immutable line evidence. A second action cannot claim the same batch.
CREATE OR REPLACE FUNCTION pos_candidate_batch_release_finality()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  matching_lines bigint;
  source_lines bigint;
BEGIN
  IF TG_OP='DELETE' THEN
    RAISE EXCEPTION 'candidate batch settlement deletion denied';
  END IF;
  IF TG_OP='INSERT' THEN
    IF NEW.outcome IS DISTINCT FROM 'PENDING' THEN
      RAISE EXCEPTION 'candidate batch settlement must begin pending';
    END IF;
    RETURN NEW;
  END IF;
  IF OLD.outcome IS DISTINCT FROM 'PENDING'
      OR NEW.outcome IS DISTINCT FROM
        (CASE OLD.action WHEN 'RELEASE' THEN 'RELEASED'
                         WHEN 'FULFILL' THEN 'FULFILLED' END)
      OR NEW.action IS DISTINCT FROM OLD.action
      OR NEW.request_id IS DISTINCT FROM OLD.request_id
      OR NEW.batch_id IS DISTINCT FROM OLD.batch_id
      OR NEW.line_count IS DISTINCT FROM OLD.line_count
      OR NEW.authority IS DISTINCT FROM OLD.authority
      OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
    RAISE EXCEPTION 'candidate batch settlement immutable';
  END IF;
  SELECT count(*) INTO source_lines
  FROM pos_internal_stock_hold_candidate_batch_lines
  WHERE batch_id=OLD.batch_id;
  SELECT count(*) INTO matching_lines
  FROM pos_internal_stock_hold_candidate_batch_lines b
  JOIN pos_internal_stock_hold_candidate_batch_release_lines l
    ON l.line_number=b.line_number AND l.hold_id=b.hold_id
      AND l.request_id=OLD.request_id
  JOIN pos_internal_stock_hold_candidate_settlements s
    ON s.request_id=l.settlement_request_id
      AND s.hold_id=b.hold_id
      AND s.action=OLD.action
      AND s.requested_atoms=b.requested_atoms
      AND s.expected_hold_version=0
      AND s.result_hold_version=1
      AND s.outcome='APPLIED'
  JOIN pos_internal_stock_hold_candidate_states h
    ON h.hold_id=b.hold_id
      AND h.original_atoms=b.requested_atoms
      AND h.remaining_atoms=0
      AND h.released_atoms=(CASE WHEN OLD.action='RELEASE' THEN b.requested_atoms ELSE 0 END)
      AND h.fulfilled_atoms=(CASE WHEN OLD.action='FULFILL' THEN b.requested_atoms ELSE 0 END)
      AND h.hold_version=1
  WHERE b.batch_id=OLD.batch_id;
  IF source_lines <> OLD.line_count OR matching_lines <> source_lines
      OR (SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_release_lines
          WHERE request_id=OLD.request_id) <> source_lines
      OR (SELECT outcome FROM pos_internal_stock_hold_candidate_batches
          WHERE batch_id=OLD.batch_id) IS DISTINCT FROM 'HELD' THEN
    RAISE EXCEPTION 'candidate batch settlement missing exact full-line evidence';
  END IF;
  RETURN NEW;
END; $$;
