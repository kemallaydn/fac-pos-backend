-- POS-ARCH-003 B3.3: REVIEW CLAIMS ONLY, never active/approved source policies.
-- V49 candidates stay PROPOSED_UNVERIFIED; this migration does not add an
-- activation route, approved policy or trusted provider/financial authority.
ALTER TABLE pos_source_policy_proposals
  ADD CONSTRAINT uk_source_policy_candidate_scope_revision
  UNIQUE (merchant_id, store_id, capability, id, proposed_version);

-- Atomic revision is for *review claims*, not a source policy version.
CREATE TABLE pos_source_policy_review_revisions (
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  capability varchar(24) NOT NULL,
  review_revision bigint NOT NULL DEFAULT 0,
  CONSTRAINT pk_source_policy_review_revision
    PRIMARY KEY (merchant_id, store_id, capability),
  CONSTRAINT fk_source_policy_review_store
    FOREIGN KEY (merchant_id, store_id) REFERENCES pos_stores(merchant_id, id),
  CONSTRAINT ck_source_policy_review_capability CHECK
    (capability IN ('CATALOG_IDENTITY','UNIT_DEFINITION','PRICE_QUOTE','INVENTORY')),
  CONSTRAINT ck_source_policy_review_revision
    CHECK (review_revision BETWEEN 0 AND 1000000000)
);

CREATE TABLE pos_source_policy_review_claims (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  capability varchar(24) NOT NULL,
  proposal_id uuid NOT NULL,
  proposal_version bigint NOT NULL,
  review_revision bigint NOT NULL,
  claimant_id uuid NOT NULL,
  review_case_ref varchar(48) NOT NULL,
  status varchar(32) NOT NULL DEFAULT 'UNVERIFIED_REVIEW_CLAIM',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_source_review_candidate FOREIGN KEY
    (merchant_id,store_id,capability,proposal_id,proposal_version)
    REFERENCES pos_source_policy_proposals
    (merchant_id,store_id,capability,id,proposed_version),
  CONSTRAINT fk_source_review_head FOREIGN KEY
    (merchant_id,store_id,capability)
    REFERENCES pos_source_policy_review_revisions
    (merchant_id,store_id,capability),
  CONSTRAINT fk_source_review_actor FOREIGN KEY (merchant_id,claimant_id)
    REFERENCES pos_merchant_memberships(merchant_id,user_id),
  CONSTRAINT uk_source_policy_review_exact_revision
    UNIQUE (merchant_id,store_id,capability,review_revision),
  CONSTRAINT ck_source_policy_review_claim_revision
    CHECK (review_revision BETWEEN 1 AND 1000000000),
  CONSTRAINT ck_source_policy_review_case_format
    CHECK (review_case_ref ~ '^CASE-[A-Z0-9-]{6,40}$'),
  CONSTRAINT ck_source_policy_review_claim_status
    CHECK (status = 'UNVERIFIED_REVIEW_CLAIM')
);

CREATE INDEX idx_source_policy_review_claim_history
  ON pos_source_policy_review_claims
  (merchant_id,store_id,capability,created_at DESC,id DESC);

-- Defense in depth: even raw SQL may not impersonate the original submitter
-- as a second reviewer, or rewrite a historical claim after insertion.
CREATE FUNCTION pos_source_review_claim_guard() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE original_proposer uuid;
BEGIN
  IF TG_OP <> 'INSERT' THEN
    RAISE EXCEPTION 'Source policy review claims are immutable';
  END IF;
  SELECT proposed_by INTO original_proposer
  FROM pos_source_policy_proposals
  WHERE merchant_id=NEW.merchant_id AND store_id=NEW.store_id
    AND capability=NEW.capability AND id=NEW.proposal_id
    AND proposed_version=NEW.proposal_version;
  IF original_proposer IS NULL OR original_proposer = NEW.claimant_id THEN
    RAISE EXCEPTION 'Source policy review requires an independent reviewer';
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER trg_source_policy_review_claim_insert_guard
  BEFORE INSERT ON pos_source_policy_review_claims
  FOR EACH ROW EXECUTE FUNCTION pos_source_review_claim_guard();
CREATE TRIGGER trg_source_policy_review_claim_immutable
  BEFORE UPDATE OR DELETE ON pos_source_policy_review_claims
  FOR EACH ROW EXECUTE FUNCTION pos_source_review_claim_guard();

-- No source policy active/approved row is created or modified in V50.
