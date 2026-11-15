-- POS-only immutable audit evidence for controlled owner and terminal changes.
-- No PAN, password, bearer token or device secret in this table.
CREATE TABLE pos_audit_events (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL REFERENCES pos_merchants(id),
  store_id uuid NULL,
  terminal_id uuid NULL,
  actor_user_id uuid NULL REFERENCES pos_users(id),
  action varchar(48) NOT NULL,
  subject_id uuid NOT NULL,
  approval_reference varchar(128) NULL,
  created_at timestamptz NOT NULL,
  CONSTRAINT ck_pos_audit_action_nonempty CHECK (length(btrim(action)) > 0),
  CONSTRAINT fk_pos_audit_store_tenant FOREIGN KEY (merchant_id, store_id)
    REFERENCES pos_stores(merchant_id, id)
);
CREATE INDEX idx_pos_audit_merchant_created ON pos_audit_events(merchant_id, created_at DESC);
CREATE INDEX idx_pos_audit_subject ON pos_audit_events(subject_id, created_at DESC);
