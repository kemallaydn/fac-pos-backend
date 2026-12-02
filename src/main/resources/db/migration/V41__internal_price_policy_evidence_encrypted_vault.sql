-- POS-ARCH-003 B1.8e.1: encrypted, append-only evidence bytes. NOT verified issuer.
-- Documents are not readable without the server's independent AES-256-GCM key.
CREATE TABLE pos_internal_price_policy_evidence_vault (
  claim_id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  claim_version bigint NOT NULL,
  claim_fingerprint varchar(64) NOT NULL,
  submitted_by uuid NOT NULL,
  sealed_by uuid NOT NULL,
  key_version smallint NOT NULL,
  nonce bytea NOT NULL,
  sealed_content bytea NOT NULL,
  status varchar(24) NOT NULL DEFAULT 'STORED_UNVERIFIED',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_price_evidence_vault_scoped_claim
    FOREIGN KEY (merchant_id, store_id, claim_id)
    REFERENCES pos_internal_price_policy_evidence_submissions
      (merchant_id, store_id, id),
  CONSTRAINT ck_price_evidence_vault_version CHECK (claim_version >= 0),
  CONSTRAINT ck_price_evidence_vault_fingerprint
    CHECK (claim_fingerprint ~ '^[0-9a-f]{64}$'),
  CONSTRAINT ck_price_evidence_vault_key_version CHECK (key_version = 1),
  CONSTRAINT ck_price_evidence_vault_nonce CHECK (octet_length(nonce) = 12),
  CONSTRAINT ck_price_evidence_vault_sealed_bytes
    CHECK (octet_length(sealed_content) BETWEEN 17 AND 2097168),
  CONSTRAINT ck_price_evidence_vault_status
    CHECK (status = 'STORED_UNVERIFIED'),
  CONSTRAINT ck_price_evidence_vault_submitter
    CHECK (submitted_by = sealed_by)
);

CREATE INDEX idx_price_evidence_vault_tenant
  ON pos_internal_price_policy_evidence_vault (merchant_id, store_id, created_at);
-- Never store plaintext, URLs, identity proofs, issuer signatures or approved policies.
-- Production runtime has SELECT-only privilege; migrations are separate.
