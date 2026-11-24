-- POS-BE-033: internal immutable funding handoff, not provider evidence or dispatch.
CREATE TABLE pos_sale_funding_seals (
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    actor_user_id uuid NOT NULL,
    sale_key_id uuid PRIMARY KEY,
    quote_id uuid NOT NULL,
    tender_version integer NOT NULL CHECK (tender_version BETWEEN 1 AND 60),
    funded_minor bigint NOT NULL CHECK (funded_minor > 0),
    sealed_at timestamptz NOT NULL,
    FOREIGN KEY (merchant_id, store_id, terminal_id, actor_user_id, sale_key_id, quote_id)
        REFERENCES pos_sale_quote_bindings
        (merchant_id, store_id, terminal_id, actor_user_id, sale_key_id, quote_id),
    FOREIGN KEY (merchant_id, sale_key_id, tender_version)
        REFERENCES pos_sale_tender_events (merchant_id, sale_key_id, event_version)
);
CREATE TRIGGER trg_pos_funding_seal_immutable BEFORE UPDATE OR DELETE ON pos_sale_funding_seals
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_funding_seal_no_truncate BEFORE TRUNCATE ON pos_sale_funding_seals
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
-- No grants, provider calls, or automatic case resolution.
