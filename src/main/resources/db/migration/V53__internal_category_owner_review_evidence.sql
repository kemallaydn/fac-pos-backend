-- POS-ARCH-003 B1.28: append-only review evidence of UNVERIFIED merchant categories.
-- An OWNER readiness recommendation is never a published/approved taxonomy,
-- verified issuer, stock/price/quote, cashier category, fiscal or sale authority.
-- Preserve historical V48 proposal/association facts against direct SQL rewrites.

CREATE FUNCTION pos_reject_internal_category_evidence_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'Internal category proposal/review evidence is append-only'
    USING ERRCODE = '23514';
END;
$$;

CREATE TRIGGER trg_internal_category_proposal_immutable
  BEFORE UPDATE OR DELETE ON pos_internal_category_proposals
  FOR EACH ROW EXECUTE FUNCTION pos_reject_internal_category_evidence_mutation();
CREATE TRIGGER trg_internal_category_proposal_no_truncate
  BEFORE TRUNCATE ON pos_internal_category_proposals
  FOR EACH STATEMENT EXECUTE FUNCTION pos_reject_internal_category_evidence_mutation();

CREATE TRIGGER trg_internal_product_category_proposal_immutable
  BEFORE UPDATE OR DELETE ON pos_internal_product_category_proposals
  FOR EACH ROW EXECUTE FUNCTION pos_reject_internal_category_evidence_mutation();
CREATE TRIGGER trg_internal_product_category_proposal_no_truncate
  BEFORE TRUNCATE ON pos_internal_product_category_proposals
  FOR EACH STATEMENT EXECUTE FUNCTION pos_reject_internal_category_evidence_mutation();

CREATE TABLE pos_internal_category_review_events (
  request_id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  category_id uuid NOT NULL,
  reviewer_id uuid NOT NULL,
  review_version bigint NOT NULL,
  decision varchar(32) NOT NULL,
  recorded_at timestamptz NOT NULL,
  CONSTRAINT fk_internal_category_review_store
    FOREIGN KEY (merchant_id, store_id) REFERENCES pos_stores(merchant_id, id),
  CONSTRAINT fk_internal_category_review_proposal
    FOREIGN KEY (merchant_id, category_id)
      REFERENCES pos_internal_category_proposals(merchant_id, id),
  CONSTRAINT fk_internal_category_review_member
    FOREIGN KEY (merchant_id, reviewer_id)
      REFERENCES pos_merchant_memberships(merchant_id, user_id),
  CONSTRAINT ck_internal_category_review_version
    CHECK (review_version BETWEEN 1 AND 1000000000000),
  CONSTRAINT ck_internal_category_review_decision
    CHECK (decision IN ('READY_FOR_FURTHER_VERIFICATION','NEEDS_REVISION')),
  CONSTRAINT uk_internal_category_review_version
    UNIQUE (merchant_id, category_id, review_version)
);
CREATE INDEX idx_internal_category_review_history
  ON pos_internal_category_review_events
  (merchant_id, category_id, review_version DESC);

-- Even a direct SQL INSERT must not fabricate a self-reviewed or non-OWNER
-- review. This is still only local internal evidence, never legal issuer trust.
CREATE FUNCTION pos_guard_internal_category_review_insert()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE previous_version bigint;
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pos_internal_category_proposals proposal
      WHERE proposal.merchant_id = NEW.merchant_id
        AND proposal.id = NEW.category_id
        AND proposal.status = 'PROPOSED_UNVERIFIED'
        AND proposal.proposed_by <> NEW.reviewer_id
  ) OR NOT EXISTS (
    SELECT 1 FROM pos_merchant_memberships member
      WHERE member.merchant_id = NEW.merchant_id
        AND member.user_id = NEW.reviewer_id
        AND member.role = 'OWNER' AND member.active = true
  ) THEN
    RAISE EXCEPTION 'Category review requires independent active OWNER'
      USING ERRCODE = '23514';
  END IF;
  SELECT COALESCE(MAX(review_version), 0)
    INTO previous_version FROM pos_internal_category_review_events
    WHERE merchant_id = NEW.merchant_id AND category_id = NEW.category_id;
  IF NEW.review_version <> previous_version + 1 THEN
    RAISE EXCEPTION 'Category review version must be contiguous'
      USING ERRCODE = '23514';
  END IF;
  RETURN NEW;
END;
$$;
CREATE TRIGGER trg_internal_category_review_insert_guard
  BEFORE INSERT ON pos_internal_category_review_events
  FOR EACH ROW EXECUTE FUNCTION pos_guard_internal_category_review_insert();

CREATE TRIGGER trg_internal_category_review_immutable
  BEFORE UPDATE OR DELETE ON pos_internal_category_review_events
  FOR EACH ROW EXECUTE FUNCTION pos_reject_internal_category_evidence_mutation();
CREATE TRIGGER trg_internal_category_review_no_truncate
  BEFORE TRUNCATE ON pos_internal_category_review_events
  FOR EACH STATEMENT EXECUTE FUNCTION pos_reject_internal_category_evidence_mutation();

-- No runtime grants added. Production app role must NOT INSERT.
