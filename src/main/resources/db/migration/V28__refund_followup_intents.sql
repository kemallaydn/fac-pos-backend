-- POS-BE-044: immutable correction/inspection obligations, not stock or fiscal effects.
CREATE TABLE pos_refund_followup_intents (
    merchant_id uuid NOT NULL,
    sale_key_id uuid NOT NULL,
    refund_id uuid NOT NULL,
    start_version integer NOT NULL,
    confirmed_version integer NOT NULL,
    start_kind varchar(16) NOT NULL DEFAULT 'START' CHECK (start_kind='START'),
    confirmed_kind varchar(16) NOT NULL DEFAULT 'CONFIRMED' CHECK (confirmed_kind='CONFIRMED'),
    allocation_mode varchar(8) NOT NULL DEFAULT 'ITEM' CHECK (allocation_mode='ITEM'),
    intent_id uuid NOT NULL,
    actor_user_id uuid NOT NULL REFERENCES pos_users(id),
    net_minor bigint NOT NULL CHECK (net_minor>=0),
    tax_minor bigint NOT NULL CHECK (tax_minor>=0),
    gross_minor bigint NOT NULL CHECK (gross_minor>0),
    created_at timestamptz NOT NULL,
    PRIMARY KEY (merchant_id,refund_id),
    UNIQUE (merchant_id,intent_id),
    UNIQUE (merchant_id,sale_key_id,refund_id,start_version),
    FOREIGN KEY (merchant_id,sale_key_id,start_version,refund_id,start_kind,allocation_mode)
        REFERENCES pos_refund_events (merchant_id,sale_key_id,event_version,refund_id,kind,allocation_mode),
    FOREIGN KEY (merchant_id,sale_key_id,confirmed_version,refund_id,confirmed_kind,allocation_mode)
        REFERENCES pos_refund_events (merchant_id,sale_key_id,event_version,refund_id,kind,allocation_mode),
    CHECK (confirmed_version>start_version),
    CHECK (net_minor+tax_minor=gross_minor)
);
CREATE TABLE pos_refund_stock_inspection_intents (
    merchant_id uuid NOT NULL,
    sale_key_id uuid NOT NULL,
    refund_id uuid NOT NULL,
    start_version integer NOT NULL,
    line_index integer NOT NULL,
    PRIMARY KEY (merchant_id,refund_id,line_index),
    FOREIGN KEY (merchant_id,sale_key_id,refund_id,start_version)
        REFERENCES pos_refund_followup_intents (merchant_id,sale_key_id,refund_id,start_version),
    FOREIGN KEY (merchant_id,sale_key_id,start_version,line_index)
        REFERENCES pos_refund_item_allocations (merchant_id,sale_key_id,event_version,line_index)
);
CREATE TRIGGER trg_pos_refund_followup_immutable BEFORE UPDATE OR DELETE ON pos_refund_followup_intents
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_refund_followup_no_truncate BEFORE TRUNCATE ON pos_refund_followup_intents
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_refund_inspection_immutable BEFORE UPDATE OR DELETE ON pos_refund_stock_inspection_intents
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_refund_inspection_no_truncate BEFORE TRUNCATE ON pos_refund_stock_inspection_intents
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
