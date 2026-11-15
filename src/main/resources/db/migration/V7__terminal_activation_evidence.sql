-- Activation is impossible by default. This table stores evidence DIGESTS,
-- never provider credentials, device private keys or raw signed receipts.
-- Bind each consumed proof to the Ed25519 public key used to verify it.
-- Earlier consumed challenges have null fingerprint and remain unusable for activation.
ALTER TABLE pos_terminal_enrollment_challenges
  ADD COLUMN verified_key_fingerprint_sha256 varchar(64),
  ADD CONSTRAINT ck_pos_proof_key_fingerprint
    CHECK (verified_key_fingerprint_sha256 IS NULL OR
      verified_key_fingerprint_sha256 ~ '^[0-9a-f]{64}
ALTER TABLE pos_terminal_trusted_device_keys
  ADD CONSTRAINT uk_pos_key_scope_id UNIQUE (merchant_id, store_id, terminal_id, id);

CREATE TABLE pos_terminal_activation_records (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  terminal_id uuid NOT NULL,
  challenge_id uuid NOT NULL,
  trusted_key_id uuid NOT NULL,
  activated_by_user_id uuid NOT NULL REFERENCES pos_users(id),
  provider_issuer varchar(100) NOT NULL,
  provider_receipt_sha256 varchar(64) NOT NULL,
  credential_expires_at timestamptz NOT NULL,
  activated_at timestamptz NOT NULL,
  CONSTRAINT fk_pos_activation_terminal FOREIGN KEY (merchant_id, store_id, terminal_id)
    REFERENCES pos_terminals(merchant_id, store_id, id),
  CONSTRAINT fk_pos_activation_challenge FOREIGN KEY (merchant_id, store_id, terminal_id, challenge_id)
    REFERENCES pos_terminal_enrollment_challenges(merchant_id, store_id, terminal_id, id),
  CONSTRAINT fk_pos_activation_key FOREIGN KEY (merchant_id, store_id, terminal_id, trusted_key_id)
    REFERENCES pos_terminal_trusted_device_keys(merchant_id, store_id, terminal_id, id),
  CONSTRAINT uk_pos_activation_terminal UNIQUE (merchant_id, store_id, terminal_id),
  CONSTRAINT uk_pos_activation_challenge UNIQUE (challenge_id),
  CONSTRAINT ck_pos_activation_receipt_hash CHECK (provider_receipt_sha256 ~ '^[0-9a-f]{64}$'),
  CONSTRAINT ck_pos_activation_expires CHECK (credential_expires_at > activated_at)
);
CREATE INDEX idx_pos_activation_key ON pos_terminal_activation_records(trusted_key_id);
),
  ADD CONSTRAINT ck_pos_proof_fingerprint_consumed
    CHECK (verified_key_fingerprint_sha256 IS NULL OR consumed_at IS NOT NULL);
ALTER TABLE pos_terminal_enrollment_challenges
  ADD CONSTRAINT uk_pos_challenge_scope_id UNIQUE (merchant_id, store_id, terminal_id, id);
ALTER TABLE pos_terminal_trusted_device_keys
  ADD CONSTRAINT uk_pos_key_scope_id UNIQUE (merchant_id, store_id, terminal_id, id);

CREATE TABLE pos_terminal_activation_records (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  terminal_id uuid NOT NULL,
  challenge_id uuid NOT NULL,
  trusted_key_id uuid NOT NULL,
  activated_by_user_id uuid NOT NULL REFERENCES pos_users(id),
  provider_issuer varchar(100) NOT NULL,
  provider_receipt_sha256 varchar(64) NOT NULL,
  credential_expires_at timestamptz NOT NULL,
  activated_at timestamptz NOT NULL,
  CONSTRAINT fk_pos_activation_terminal FOREIGN KEY (merchant_id, store_id, terminal_id)
    REFERENCES pos_terminals(merchant_id, store_id, id),
  CONSTRAINT fk_pos_activation_challenge FOREIGN KEY (merchant_id, store_id, terminal_id, challenge_id)
    REFERENCES pos_terminal_enrollment_challenges(merchant_id, store_id, terminal_id, id),
  CONSTRAINT fk_pos_activation_key FOREIGN KEY (merchant_id, store_id, terminal_id, trusted_key_id)
    REFERENCES pos_terminal_trusted_device_keys(merchant_id, store_id, terminal_id, id),
  CONSTRAINT uk_pos_activation_terminal UNIQUE (merchant_id, store_id, terminal_id),
  CONSTRAINT uk_pos_activation_challenge UNIQUE (challenge_id),
  CONSTRAINT ck_pos_activation_receipt_hash CHECK (provider_receipt_sha256 ~ '^[0-9a-f]{64}$'),
  CONSTRAINT ck_pos_activation_expires CHECK (credential_expires_at > activated_at)
);
CREATE INDEX idx_pos_activation_key ON pos_terminal_activation_records(trusted_key_id);
