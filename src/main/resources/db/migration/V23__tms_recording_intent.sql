-- POS-BE-034: dormant single-use TMS recording intent; no transport/worker.
CREATE TABLE pos_tms_recording_intents (
    sale_key_id uuid PRIMARY KEY REFERENCES pos_sale_funding_seals(sale_key_id),
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    actor_user_id uuid NOT NULL,
    quote_id uuid NOT NULL,
    recording_event_id uuid NOT NULL,
    created_at timestamptz NOT NULL,
    UNIQUE (merchant_id, recording_event_id),
    FOREIGN KEY (merchant_id, store_id, terminal_id, actor_user_id, sale_key_id, quote_id)
        REFERENCES pos_sale_quote_bindings
        (merchant_id, store_id, terminal_id, actor_user_id, sale_key_id, quote_id)
);
CREATE TRIGGER trg_pos_tms_intent_immutable BEFORE UPDATE OR DELETE ON pos_tms_recording_intents
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_tms_intent_no_truncate BEFORE TRUNCATE ON pos_tms_recording_intents
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
