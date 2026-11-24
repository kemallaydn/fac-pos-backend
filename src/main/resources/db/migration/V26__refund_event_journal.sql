-- POS-BE-041: dormant refund history and separate uncertainty review.
ALTER TABLE pos_sale_tender_events ADD CONSTRAINT uk_pos_refund_original_event
    UNIQUE (merchant_id,sale_key_id,event_version,attempt_id,kind);
CREATE TABLE pos_refund_events (
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    original_actor_id uuid NOT NULL,
    actor_user_id uuid NOT NULL REFERENCES pos_users(id),
    sale_key_id uuid NOT NULL REFERENCES pos_sale_funding_seals(sale_key_id),
    quote_id uuid NOT NULL,
    event_version integer NOT NULL CHECK (event_version BETWEEN 1 AND 300),
    event_id uuid NOT NULL,
    refund_id uuid NOT NULL,
    original_tender_id uuid NOT NULL,
    original_tender_version integer NOT NULL,
    original_kind varchar(16) NOT NULL DEFAULT 'CONFIRMED' CHECK (original_kind='CONFIRMED'),
    kind varchar(16) NOT NULL CHECK (kind IN ('START','UNKNOWN','CONFIRMED','DECLINED')),
    amount_minor bigint,
    evidence_id uuid,
    recorded_at timestamptz NOT NULL,
    PRIMARY KEY (merchant_id,sale_key_id,event_version),
    UNIQUE (merchant_id,event_id),
    UNIQUE (merchant_id,sale_key_id,event_version,refund_id,kind),
    FOREIGN KEY (merchant_id,store_id,terminal_id,original_actor_id,sale_key_id,quote_id)
        REFERENCES pos_sale_quote_bindings
        (merchant_id,store_id,terminal_id,actor_user_id,sale_key_id,quote_id),
    FOREIGN KEY (merchant_id,sale_key_id,original_tender_version,original_tender_id,original_kind)
        REFERENCES pos_sale_tender_events (merchant_id,sale_key_id,event_version,attempt_id,kind),
    CHECK ((kind='START' AND amount_minor IS NOT NULL AND amount_minor>0 AND evidence_id IS NULL)
        OR (kind='UNKNOWN' AND amount_minor IS NULL AND evidence_id IS NULL)
        OR (kind='CONFIRMED' AND amount_minor IS NOT NULL AND amount_minor>0 AND evidence_id IS NOT NULL)
        OR (kind='DECLINED' AND amount_minor IS NOT NULL AND amount_minor=0 AND evidence_id IS NOT NULL))
);
CREATE UNIQUE INDEX uk_pos_refund_start ON pos_refund_events (merchant_id,refund_id) WHERE kind='START';
CREATE UNIQUE INDEX uk_pos_refund_evidence ON pos_refund_events (merchant_id,evidence_id) WHERE evidence_id IS NOT NULL;
CREATE TABLE pos_refund_review_intents (
    merchant_id uuid NOT NULL,
    sale_key_id uuid NOT NULL,
    refund_id uuid NOT NULL,
    event_version integer NOT NULL,
    kind varchar(16) NOT NULL DEFAULT 'UNKNOWN' CHECK (kind='UNKNOWN'),
    opened_at timestamptz NOT NULL,
    PRIMARY KEY (merchant_id,refund_id),
    FOREIGN KEY (merchant_id,sale_key_id,event_version,refund_id,kind)
        REFERENCES pos_refund_events (merchant_id,sale_key_id,event_version,refund_id,kind)
);
CREATE TRIGGER trg_pos_refund_immutable BEFORE UPDATE OR DELETE ON pos_refund_events
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_refund_no_truncate BEFORE TRUNCATE ON pos_refund_events
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_refund_review_immutable BEFORE UPDATE OR DELETE ON pos_refund_review_intents
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_refund_review_no_truncate BEFORE TRUNCATE ON pos_refund_review_intents
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
