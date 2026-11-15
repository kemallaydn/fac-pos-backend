-- POS-only durable proof-of-possession challenges.
-- Stores SHA-256 nonce digest, never the raw challenge nonce or private key.
-- No terminal activation, provider token or fiscal claim in this migration.
ALTER TABLE pos_terminals
  ADD CONSTRAINT uk_pos_terminal_tenant_id UNIQUE (merchant_id, store_id, id);

CREATE TABLE pos_terminal_enrollment_challenges (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  terminal_id uuid NOT NULL,
  issued_by_user_id uuid NOT NULL REFERENCES pos_users(id),
  nonce_sha256 varchar(64) NOT NULL,
  issued_at timestamptz NOT NULL,
  expires_at timestamptz NOT NULL,
  consumed_at timestamptz,
  CONSTRAINT fk_pos_terminal_challenge_scope
    FOREIGN KEY (merchant_id, store_id, terminal_id)
    REFERENCES pos_terminals(merchant_id, store_id, id),
  CONSTRAINT ck_pos_terminal_challenge_expiry CHECK (expires_at > issued_at),
  CONSTRAINT ck_pos_terminal_challenge_consumption
    CHECK (consumed_at IS NULL OR consumed_at >= issued_at)
);
CREATE INDEX idx_pos_terminal_challenges_device
  ON pos_terminal_enrollment_challenges(merchant_id, store_id, terminal_id, expires_at DESC);
