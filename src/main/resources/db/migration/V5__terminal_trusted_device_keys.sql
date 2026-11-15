-- POS-only externally attested device public keys. NEVER store private keys.
-- Admission is disabled until a trusted hardware/manufacturer authority is installed.
CREATE TABLE pos_terminal_trusted_device_keys (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  terminal_id uuid NOT NULL,
  public_key_spki_base64 varchar(256) NOT NULL,
  key_fingerprint_sha256 varchar(64) NOT NULL,
  attestation_issuer varchar(100) NOT NULL,
  attestation_evidence_sha256 varchar(64) NOT NULL,
  approved_by_user_id uuid NOT NULL REFERENCES pos_users(id),
  attested_at timestamptz NOT NULL,
  expires_at timestamptz NOT NULL,
  created_at timestamptz NOT NULL,
  revoked_at timestamptz,
  CONSTRAINT fk_pos_trusted_device_key_scope
    FOREIGN KEY (merchant_id, store_id, terminal_id)
    REFERENCES pos_terminals (merchant_id, store_id, id),
  CONSTRAINT ck_pos_trusted_device_key_expiry CHECK (expires_at > attested_at),
  CONSTRAINT ck_pos_trusted_device_key_revocation
    CHECK (revoked_at IS NULL OR revoked_at >= created_at),
  CONSTRAINT ck_pos_trusted_device_key_fingerprint
    CHECK (key_fingerprint_sha256 ~ '^[0-9a-f]{64}$'),
  CONSTRAINT ck_pos_trusted_device_key_evidence
    CHECK (attestation_evidence_sha256 ~ '^[0-9a-f]{64}$'),
  CONSTRAINT uk_pos_trusted_key_fingerprint
    UNIQUE (terminal_id, key_fingerprint_sha256)
);

-- At most one unrevoked trust binding per terminal, even under racing workers.
CREATE UNIQUE INDEX uk_pos_trusted_active_terminal
  ON pos_terminal_trusted_device_keys (terminal_id) WHERE revoked_at IS NULL;
CREATE INDEX idx_pos_trusted_key_scope
  ON pos_terminal_trusted_device_keys (merchant_id, store_id, terminal_id);
