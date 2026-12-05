-- POS-ARCH-003 B3.5a. Digest metadata is NOT a verified evidence artifact.
-- No credentials, URLs, documents, price/stock payloads, provider approval or active policy.
CREATE TABLE pos_external_provider_evidence_submissions (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  capability varchar(24) NOT NULL,
  proposal_id uuid NOT NULL,
  proposal_version bigint NOT NULL,
  provider_key varchar(40) NOT NULL,
  evidence_kind varchar(32) NOT NULL,
  contract_version varchar(40) NOT NULL,
  artifact_sha256 varchar(64) NOT NULL,
  review_case_ref varchar(48) NOT NULL,
  observed_at timestamptz NOT NULL,
  expires_at timestamptz NOT NULL,
  submitted_by uuid NOT NULL,
  status varchar(24) NOT NULL DEFAULT 'SUBMITTED_UNVERIFIED',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_external_evidence_candidate FOREIGN KEY
    (merchant_id,store_id,capability,proposal_id,proposal_version)
    REFERENCES pos_source_policy_proposals
    (merchant_id,store_id,capability,id,proposed_version),
  CONSTRAINT fk_external_evidence_actor FOREIGN KEY (merchant_id, submitted_by)
    REFERENCES pos_merchant_memberships(merchant_id,user_id),
  CONSTRAINT uk_external_evidence_identical_digest
    UNIQUE (merchant_id,store_id,proposal_id,evidence_kind,artifact_sha256),
  CONSTRAINT ck_external_evidence_kind CHECK (evidence_kind IN
    ('CONTRACT_FIXTURE','TLS_TRUST_CHAIN','AUTH_SCOPE_MATRIX','UNIT_MAPPING',
     'MONEY_TAX_PRECISION','STOCK_READ_SEMANTICS',
     'STOCK_COMMIT_IDEMPOTENCY','OUTAGE_RECONCILIATION')),
  CONSTRAINT ck_external_evidence_provider CHECK (
    provider_key ~ '^[a-z][a-z0-9_-]{0,39}$'),
  CONSTRAINT ck_external_evidence_contract CHECK (
    contract_version ~ '^[A-Za-z0-9][A-Za-z0-9._-]{0,39}$'),
  CONSTRAINT ck_external_evidence_sha256 CHECK (
    artifact_sha256 ~ '^[0-9a-f]{64}$'),
  CONSTRAINT ck_external_evidence_case CHECK (
    review_case_ref ~ '^CASE-[A-Z0-9-]{6,40}$'),
  CONSTRAINT ck_external_evidence_interval CHECK (
    expires_at > observed_at
    AND expires_at <= observed_at + interval '180 days'),
  CONSTRAINT ck_external_evidence_unverified CHECK (
    status = 'SUBMITTED_UNVERIFIED')
);
CREATE INDEX idx_external_evidence_candidate_history
  ON pos_external_provider_evidence_submissions
  (merchant_id,store_id,proposal_id,created_at DESC,id DESC);

-- DB guard is essential: a composite FK alone cannot prove provider_key
-- equality or reject an INTERNAL candidate used to forge external evidence.
-- Also makes the submission ledger append-only, including direct SQL.
CREATE FUNCTION pos_external_evidence_guard() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE candidate_source varchar(8);
DECLARE candidate_provider varchar(40);
BEGIN
  IF TG_OP <> 'INSERT' THEN
    RAISE EXCEPTION 'Provider evidence submissions are immutable';
  END IF;
  SELECT source_type, provider_key
    INTO candidate_source, candidate_provider
  FROM pos_source_policy_proposals
  WHERE merchant_id = NEW.merchant_id AND store_id = NEW.store_id
    AND capability = NEW.capability AND id = NEW.proposal_id
    AND proposed_version = NEW.proposal_version
    AND status = 'PROPOSED_UNVERIFIED';
  IF candidate_source IS DISTINCT FROM 'EXTERNAL'
      OR candidate_provider IS DISTINCT FROM NEW.provider_key THEN
    RAISE EXCEPTION 'Unverified evidence must match exact EXTERNAL candidate provider';
  END IF;
  RETURN NEW;
END;
$$;
CREATE TRIGGER trg_external_evidence_insert_guard
  BEFORE INSERT ON pos_external_provider_evidence_submissions
  FOR EACH ROW EXECUTE FUNCTION pos_external_evidence_guard();
CREATE TRIGGER trg_external_evidence_immutable
  BEFORE UPDATE OR DELETE ON pos_external_provider_evidence_submissions
  FOR EACH ROW EXECUTE FUNCTION pos_external_evidence_guard();

-- Submission status cannot be upgraded here. A SHA256 typed by a human
-- does NOT prove a file exists, was received, was signed or passed staging.
