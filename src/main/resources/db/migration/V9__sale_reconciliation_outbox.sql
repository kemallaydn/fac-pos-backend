-- POS-BE-007: durable reconciliation intake and outbox intent ONLY.
-- A case is NOT a confirmed payment, a posted sale, or permission to retry.
-- No outbox worker, payment provider or public financial HTTP endpoint exists.
ALTER TABLE pos_sale_idempotency_keys
  ADD CONSTRAINT uk_pos_sale_key_scoped_id
  UNIQUE (merchant_id, store_id, terminal_id, id);

CREATE TABLE pos_sale_reconciliation_cases (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  terminal_id uuid NOT NULL,
  sale_key_id uuid NOT NULL,
  opened_by_user_id uuid NOT NULL REFERENCES pos_users (id),
  reason_code varchar(32) NOT NULL,
  status varchar(24) NOT NULL DEFAULT 'OPEN',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_pos_reconcile_sale_scoped
    FOREIGN KEY (merchant_id, store_id, terminal_id, sale_key_id)
    REFERENCES pos_sale_idempotency_keys (merchant_id, store_id, terminal_id, id),
  CONSTRAINT uk_pos_reconcile_sale_key UNIQUE (merchant_id, sale_key_id),
  CONSTRAINT uk_pos_reconcile_scoped_id UNIQUE (merchant_id, store_id, terminal_id, id),
  CONSTRAINT ck_pos_reconcile_reason CHECK (reason_code IN (
    'PAYMENT_UNCERTAIN','TMS_UNCERTAIN','TMS_REJECTED','LOCAL_ACK_LOST','DEVICE_RECOVERY'
  )),
  CONSTRAINT ck_pos_reconcile_status CHECK (status IN ('OPEN'))
);
CREATE INDEX idx_pos_reconcile_scope ON pos_sale_reconciliation_cases
  (merchant_id, store_id, status, created_at DESC);

CREATE TABLE pos_sale_sync_outbox (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  terminal_id uuid NOT NULL,
  reconciliation_case_id uuid NOT NULL,
  event_type varchar(48) NOT NULL,
  delivery_state varchar(24) NOT NULL DEFAULT 'PENDING',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_pos_sync_case_scope
    FOREIGN KEY (merchant_id, store_id, terminal_id, reconciliation_case_id)
    REFERENCES pos_sale_reconciliation_cases (merchant_id, store_id, terminal_id, id),
  CONSTRAINT uk_pos_sync_case_event UNIQUE (merchant_id, reconciliation_case_id, event_type),
  CONSTRAINT ck_pos_sync_event CHECK (event_type = 'RECONCILIATION_REQUESTED'),
  CONSTRAINT ck_pos_sync_state CHECK (delivery_state = 'PENDING')
);
CREATE INDEX idx_pos_sync_pending ON pos_sale_sync_outbox (delivery_state, created_at);

-- Rows deliberately have no provider credential, PAN, CVV, customer JSON or
-- user-supplied sales document. Every event remains PENDING until a separately
-- authorized and fully tested consumer/reconciliation contract exists.
