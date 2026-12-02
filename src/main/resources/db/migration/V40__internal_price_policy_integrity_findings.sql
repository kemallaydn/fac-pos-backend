-- POS-ARCH-003 B1.8d. Server-computed SHA-256 content integrity ONLY.
-- Matching bytes do NOT prove authorship, issuer, correctness, legal validity or
-- the existence of merchant-approved price, unit, tax or effective policy.
ALTER TABLE pos_internal_price_policy_evidence_submissions
  ADD CONSTRAINT uk_price_integrity_claim_parent UNIQUE (merchant_id, store_id, id);

CREATE TABLE pos_internal_price_policy_integrity_findings (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  claim_id uuid NOT NULL,
  claim_fingerprint varchar(64) NOT NULL,
  observed_fingerprint varchar(64) NOT NULL,
  submitted_by uuid NOT NULL,
  reviewed_by uuid NOT NULL,
  outcome varchar(24) NOT NULL,
  status varchar(16) NOT NULL DEFAULT 'INTEGRITY_ONLY',
  reviewed_at timestamptz NOT NULL,
  CONSTRAINT fk_price_integrity_scoped_claim FOREIGN KEY (merchant_id, store_id, claim_id)
    REFERENCES pos_internal_price_policy_evidence_submissions (merchant_id, store_id, id),
  CONSTRAINT ck_price_integrity_separate_reviewer CHECK (reviewed_by <> submitted_by),
  CONSTRAINT ck_price_integrity_claim_fingerprint
    CHECK (claim_fingerprint ~ '^[0-9a-f]{64}$'),
  CONSTRAINT ck_price_integrity_observed_fingerprint
    CHECK (observed_fingerprint ~ '^[0-9a-f]{64}$'),
  CONSTRAINT ck_price_integrity_outcome
    CHECK (outcome IN ('MATCHED_UNVERIFIED', 'MISMATCH')),
  CONSTRAINT ck_price_integrity_consistent_outcome
    CHECK ((outcome = 'MATCHED_UNVERIFIED' AND claim_fingerprint = observed_fingerprint)
        OR (outcome = 'MISMATCH' AND claim_fingerprint <> observed_fingerprint)),
  CONSTRAINT ck_price_integrity_status CHECK (status = 'INTEGRITY_ONLY'),
  CONSTRAINT uk_price_integrity_one_find_per_claim UNIQUE (merchant_id, store_id, claim_id)
);

CREATE INDEX idx_price_integrity_scoped_history
  ON pos_internal_price_policy_integrity_findings
  (merchant_id, store_id, reviewed_at, id);

-- No APPROVED, VERIFIED, LIVE, EFFECTIVE or PUBLISHED state. No price/quote FK.
-- Raw bytes and source document identifiers are NEVER stored in this table.
