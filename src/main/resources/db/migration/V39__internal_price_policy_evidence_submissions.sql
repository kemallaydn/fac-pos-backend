-- POS-ARCH-003 B1.8c. Submitted fingerprint CLAIMS, NEVER verified/approved price policy.
-- Migrator owns schema; production runtime is read-only for this relation.
ALTER TABLE pos_internal_price_review_proposals
    ADD CONSTRAINT uk_price_review_evidence_parent
    UNIQUE (merchant_id, store_id, id);

CREATE TABLE pos_internal_price_policy_evidence_submissions (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    proposal_id uuid NOT NULL,
    draft_version bigint NOT NULL,
    category varchar(12) NOT NULL,
    evidence_fingerprint varchar(64) NOT NULL,
    submitted_by uuid NOT NULL,
    status varchar(24) NOT NULL DEFAULT 'SUBMITTED_UNVERIFIED',
    submitted_at timestamptz NOT NULL,
    CONSTRAINT fk_price_policy_evidence_scoped_proposal
        FOREIGN KEY (merchant_id, store_id, proposal_id)
        REFERENCES pos_internal_price_review_proposals (merchant_id, store_id, id),
    CONSTRAINT ck_price_policy_evidence_version CHECK (draft_version >= 0),
    CONSTRAINT ck_price_policy_evidence_category
        CHECK (category IN ('CURRENCY', 'UNIT', 'TAX', 'ROUNDING', 'VALIDITY')),
    CONSTRAINT ck_price_policy_evidence_fingerprint
        CHECK (evidence_fingerprint ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_price_policy_evidence_status
        CHECK (status = 'SUBMITTED_UNVERIFIED'),
    CONSTRAINT uk_price_policy_evidence_exact_claim
        UNIQUE (merchant_id, store_id, proposal_id, category, evidence_fingerprint)
);

CREATE INDEX idx_price_policy_evidence_scoped_history
    ON pos_internal_price_policy_evidence_submissions
    (merchant_id, store_id, proposal_id, submitted_at, id);

-- This table stores no raw document, URI, tax rate, effective price, APPROVED
-- status, signer, provider authentication or policy verification. No checkout FK.
