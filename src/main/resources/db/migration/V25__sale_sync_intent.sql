-- POS-BE-036: immutable sync preparation; no sender, worker or settlement.
CREATE TABLE pos_sale_sync_intents (
    sale_key_id uuid PRIMARY KEY REFERENCES pos_fiscal_receipt_intents(sale_key_id),
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    actor_user_id uuid NOT NULL,
    quote_id uuid NOT NULL,
    sync_event_id uuid NOT NULL,
    expected_version integer NOT NULL CHECK (expected_version BETWEEN 4 AND 6),
    created_at timestamptz NOT NULL,
    UNIQUE (merchant_id, sync_event_id),
    FOREIGN KEY (merchant_id, store_id, terminal_id, actor_user_id, sale_key_id, quote_id)
        REFERENCES pos_sale_quote_bindings
        (merchant_id, store_id, terminal_id, actor_user_id, sale_key_id, quote_id)
);
CREATE TRIGGER trg_pos_sale_sync_intent_immutable BEFORE UPDATE OR DELETE ON pos_sale_sync_intents
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_sale_sync_intent_no_truncate BEFORE TRUNCATE ON pos_sale_sync_intents
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
