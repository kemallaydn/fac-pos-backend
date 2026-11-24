-- POS-BE-047: internal cancellation of an unsealed, zero-funded sale only.
CREATE TABLE pos_local_sale_cancellations (
    sale_key_id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    original_actor_id uuid NOT NULL,
    quote_id uuid NOT NULL,
    actor_user_id uuid NOT NULL REFERENCES pos_users(id),
    cancellation_id uuid NOT NULL,
    tender_version integer NOT NULL CHECK (tender_version BETWEEN 0 AND 60),
    cancelled_at timestamptz NOT NULL,
    UNIQUE (merchant_id,cancellation_id),
    FOREIGN KEY (merchant_id,store_id,terminal_id,original_actor_id,sale_key_id,quote_id)
        REFERENCES pos_sale_quote_bindings
        (merchant_id,store_id,terminal_id,actor_user_id,sale_key_id,quote_id)
);
CREATE TRIGGER trg_pos_local_cancel_immutable BEFORE UPDATE OR DELETE ON pos_local_sale_cancellations
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_local_cancel_no_truncate BEFORE TRUNCATE ON pos_local_sale_cancellations
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
-- No production runtime grants.
