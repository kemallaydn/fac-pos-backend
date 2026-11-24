-- POS-BE-043: immutable item allocation attached to the same monetary START.
ALTER TABLE pos_refund_events ADD COLUMN allocation_mode varchar(8) NOT NULL DEFAULT 'MONEY'
    CHECK (allocation_mode IN ('MONEY','ITEM'));
ALTER TABLE pos_refund_events ADD CONSTRAINT uk_pos_refund_allocation_event
    UNIQUE (merchant_id,sale_key_id,event_version,refund_id,kind,allocation_mode);
CREATE TABLE pos_refund_item_allocations (
    merchant_id uuid NOT NULL,
    sale_key_id uuid NOT NULL,
    event_version integer NOT NULL,
    refund_id uuid NOT NULL,
    kind varchar(16) NOT NULL DEFAULT 'START' CHECK (kind='START'),
    allocation_mode varchar(8) NOT NULL DEFAULT 'ITEM' CHECK (allocation_mode='ITEM'),
    line_index integer NOT NULL CHECK (line_index BETWEEN 0 AND 499),
    quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 100000),
    net_minor bigint NOT NULL CHECK (net_minor>=0),
    tax_minor bigint NOT NULL CHECK (tax_minor>=0),
    gross_minor bigint NOT NULL CHECK (gross_minor>=0),
    PRIMARY KEY (merchant_id,sale_key_id,event_version,line_index),
    FOREIGN KEY (merchant_id,sale_key_id,event_version,refund_id,kind,allocation_mode)
        REFERENCES pos_refund_events (merchant_id,sale_key_id,event_version,refund_id,kind,allocation_mode),
    CHECK (net_minor+tax_minor=gross_minor)
);
CREATE TRIGGER trg_pos_refund_item_immutable BEFORE UPDATE OR DELETE ON pos_refund_item_allocations
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_refund_item_no_truncate BEFORE TRUNCATE ON pos_refund_item_allocations
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
