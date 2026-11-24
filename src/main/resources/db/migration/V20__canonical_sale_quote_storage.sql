-- POS-BE-030: dormant immutable quote archive and single reservation binding.
-- No price authority, payment authorization, or runtime grants.
CREATE TABLE pos_sale_quotes (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    actor_user_id uuid NOT NULL REFERENCES pos_users(id),
    draft_id uuid NOT NULL,
    draft_version integer NOT NULL CHECK (draft_version >= 1),
    issued_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    document_sha256 varchar(64) NOT NULL CHECK (document_sha256 ~ '^[0-9a-f]{64}$'),
    canonical_document bytea NOT NULL CHECK (octet_length(canonical_document) BETWEEN 1 AND 262144),
    CONSTRAINT ck_pos_quote_time CHECK (expires_at > issued_at),
    CONSTRAINT fk_pos_quote_terminal FOREIGN KEY (merchant_id, store_id, terminal_id)
        REFERENCES pos_terminals(merchant_id, store_id, id),
    CONSTRAINT uk_pos_quote_binding_scope UNIQUE
        (merchant_id, store_id, terminal_id, actor_user_id, id, document_sha256)
);
-- Draft is deliberately not a live FK: deleting an unpriced draft must not erase
-- archived evidence. The journal checks current version/owner under a row lock.
ALTER TABLE pos_sale_idempotency_keys ADD CONSTRAINT uk_pos_sale_key_quote_binding
    UNIQUE (merchant_id, store_id, terminal_id, created_by_user_id, id, payload_sha256);

CREATE TABLE pos_sale_quote_bindings (
    quote_id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    actor_user_id uuid NOT NULL,
    sale_key_id uuid NOT NULL UNIQUE,
    document_sha256 varchar(64) NOT NULL,
    bound_at timestamptz NOT NULL,
    CONSTRAINT fk_pos_quote_binding_quote FOREIGN KEY
        (merchant_id, store_id, terminal_id, actor_user_id, quote_id, document_sha256)
        REFERENCES pos_sale_quotes
        (merchant_id, store_id, terminal_id, actor_user_id, id, document_sha256),
    CONSTRAINT fk_pos_quote_binding_sale FOREIGN KEY
        (merchant_id, store_id, terminal_id, actor_user_id, sale_key_id, document_sha256)
        REFERENCES pos_sale_idempotency_keys
        (merchant_id, store_id, terminal_id, created_by_user_id, id, payload_sha256)
);

CREATE TRIGGER trg_pos_quote_immutable BEFORE UPDATE OR DELETE ON pos_sale_quotes
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_quote_no_truncate BEFORE TRUNCATE ON pos_sale_quotes
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_quote_binding_immutable BEFORE UPDATE OR DELETE ON pos_sale_quote_bindings
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_quote_binding_no_truncate BEFORE TRUNCATE ON pos_sale_quote_bindings
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
