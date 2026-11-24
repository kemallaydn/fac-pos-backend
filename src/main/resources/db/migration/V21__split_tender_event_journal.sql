-- POS-BE-032: dormant append-only tender history, not payment authorization.
ALTER TABLE pos_sale_quote_bindings ADD CONSTRAINT uk_pos_tender_binding_scope
    UNIQUE (merchant_id, store_id, terminal_id, actor_user_id, sale_key_id, quote_id);
CREATE TABLE pos_sale_tender_events (
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    actor_user_id uuid NOT NULL,
    sale_key_id uuid NOT NULL,
    quote_id uuid NOT NULL,
    event_version integer NOT NULL CHECK (event_version BETWEEN 1 AND 60),
    event_id uuid NOT NULL,
    attempt_id uuid NOT NULL,
    kind varchar(16) NOT NULL CHECK (kind IN ('START','UNKNOWN','CONFIRMED','DECLINED')),
    method varchar(8),
    amount_minor bigint,
    evidence_id uuid,
    recorded_at timestamptz NOT NULL,
    PRIMARY KEY (merchant_id, sale_key_id, event_version),
    UNIQUE (merchant_id, event_id),
    FOREIGN KEY (merchant_id, store_id, terminal_id, actor_user_id, sale_key_id, quote_id)
        REFERENCES pos_sale_quote_bindings
        (merchant_id, store_id, terminal_id, actor_user_id, sale_key_id, quote_id),
    CHECK (
        (kind='START' AND method IS NOT NULL AND method IN ('CASH','CARD')
            AND amount_minor IS NOT NULL AND amount_minor>0 AND evidence_id IS NULL)
        OR (kind='UNKNOWN' AND method IS NULL AND amount_minor IS NULL AND evidence_id IS NULL)
        OR (kind='CONFIRMED' AND method IS NULL AND amount_minor IS NOT NULL
            AND amount_minor>0 AND evidence_id IS NOT NULL)
        OR (kind='DECLINED' AND method IS NULL AND amount_minor IS NOT NULL
            AND amount_minor=0 AND evidence_id IS NOT NULL)
    )
);
CREATE UNIQUE INDEX uk_pos_tender_attempt_start ON pos_sale_tender_events (merchant_id,attempt_id)
    WHERE kind='START';
CREATE UNIQUE INDEX uk_pos_tender_evidence ON pos_sale_tender_events (merchant_id,evidence_id)
    WHERE evidence_id IS NOT NULL;
CREATE TRIGGER trg_pos_tender_events_immutable BEFORE UPDATE OR DELETE ON pos_sale_tender_events
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_tender_events_no_truncate BEFORE TRUNCATE ON pos_sale_tender_events
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
