-- POS-BE-006 / server-only idempotency reservation.
-- RESERVED means "identifier accepted", NOT "paid" or "sale recorded".
-- Financial commands, provider retry and public HTTP routes remain disabled.
CREATE TABLE pos_sale_idempotency_keys (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    client_transaction_id uuid NOT NULL,
    payload_sha256 varchar(64) NOT NULL,
    created_by_user_id uuid NOT NULL REFERENCES pos_users (id),
    state varchar(32) NOT NULL DEFAULT 'RESERVED',
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT fk_pos_sale_key_terminal_scope
        FOREIGN KEY (merchant_id, store_id, terminal_id)
        REFERENCES pos_terminals (merchant_id, store_id, id),
    -- A client transaction cannot be replayed on a different store or terminal
    -- under the SAME merchant, even if the payload itself is unchanged.
    CONSTRAINT uk_pos_sale_key_merchant_transaction UNIQUE (merchant_id, client_transaction_id),
    CONSTRAINT ck_pos_sale_key_digest CHECK (payload_sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_pos_sale_key_state CHECK (state IN ('RESERVED')),
    CONSTRAINT ck_pos_sale_key_time CHECK (updated_at >= created_at)
);
CREATE INDEX idx_pos_sale_key_scope
    ON pos_sale_idempotency_keys (merchant_id, store_id, terminal_id, created_at DESC);

-- No destructive cleanup/expiry: deleting an idempotency key can re-enable
-- duplicate financial processing. Any future retention requires a separate,
-- audited financial retention and replay-window policy.
