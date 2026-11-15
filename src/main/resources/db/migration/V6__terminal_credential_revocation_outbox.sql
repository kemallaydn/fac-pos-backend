-- Durable intent for external terminal credential revocation; no provider calls yet.
-- A revoked terminal must never silently lose its remote-cleanup obligation.
CREATE TABLE pos_terminal_credential_revocations (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  terminal_id uuid NOT NULL,
  requested_by_user_id uuid NOT NULL REFERENCES pos_users(id),
  status varchar(20) NOT NULL DEFAULT 'PENDING',
  requested_at timestamptz NOT NULL,
  acknowledged_at timestamptz,
  CONSTRAINT fk_pos_credential_revocation_scope
    FOREIGN KEY (merchant_id, store_id, terminal_id)
    REFERENCES pos_terminals(merchant_id, store_id, id),
  CONSTRAINT uk_pos_credential_revocation_terminal
    UNIQUE(merchant_id, store_id, terminal_id),
  CONSTRAINT ck_pos_credential_revocation_status
    CHECK (status IN ('PENDING', 'ACKNOWLEDGED')),
  CONSTRAINT ck_pos_credential_revocation_ack
    CHECK (
      (status = 'PENDING' AND acknowledged_at IS NULL)
      OR (status = 'ACKNOWLEDGED' AND acknowledged_at IS NOT NULL AND acknowledged_at >= requested_at)
    )
);
CREATE INDEX idx_pos_terminal_revocation_pending
  ON pos_terminal_credential_revocations (requested_at, id) WHERE status = 'PENDING';
