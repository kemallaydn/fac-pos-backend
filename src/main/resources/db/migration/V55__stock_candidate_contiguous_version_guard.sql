-- B1.32: strict consecutive version ordering for SIMULATION_ONLY_UNVERIFIED evidence.
-- Locks the existing merchant/product row to serialize all candidate insert
-- checks for that product, including sibling stores and proposed units.
-- No real inventory authority, balance projection or runtime write grants.
CREATE FUNCTION pos_guard_stock_candidate_insert_version()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  prior_version bigint;
BEGIN
  -- FK is still the final authority; this lock additionally serializes
  -- concurrent candidate writers for a product before MAX(version) is read.
  PERFORM 1 FROM pos_internal_catalog_products p
    WHERE p.merchant_id = NEW.merchant_id AND p.id = NEW.product_id
    FOR UPDATE;
  IF NOT FOUND THEN
    RAISE EXCEPTION 'Stock candidate product scope unavailable'
      USING ERRCODE = '23514';
  END IF;

  SELECT COALESCE(MAX(e.candidate_version), 0)
    INTO prior_version
    FROM pos_internal_stock_candidate_events e
    WHERE e.merchant_id = NEW.merchant_id
      AND e.store_id = NEW.store_id
      AND e.product_id = NEW.product_id
      AND e.unit_proposal_id = NEW.unit_proposal_id;

  IF NEW.candidate_version <> prior_version + 1 THEN
    RAISE EXCEPTION 'Stock candidate revision must be contiguous'
      USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END;
$$;
CREATE TRIGGER trg_stock_candidate_version_insert
  BEFORE INSERT ON pos_internal_stock_candidate_events
  FOR EACH ROW EXECUTE FUNCTION pos_guard_stock_candidate_insert_version();

-- Existing V54 immutable UPDATE/DELETE/TRUNCATE restrictions remain intact.
-- Production runtime role retains no INSERT/UPDATE/DELETE privileges.
