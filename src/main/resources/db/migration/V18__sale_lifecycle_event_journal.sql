-- POS-BE-025: dormant append-only sale lifecycle event metadata.
-- No provider authority, payment route, amount or financial operation.
CREATE TABLE pos_sale_lifecycle_events (
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    sale_key_id uuid NOT NULL,
    event_version integer NOT NULL CHECK (event_version BETWEEN 1 AND 12),
    event_id uuid NOT NULL,
    actor_user_id uuid NOT NULL REFERENCES pos_users(id),
    event_type varchar(40) NOT NULL CHECK (event_type IN (
        'START_PAYMENT','PAYMENT_UNKNOWN','VERIFIED_FULL_PAYMENT','VERIFIED_PAYMENT_DECLINED',
        'START_RECORDING','RECORDING_UNKNOWN','VERIFIED_RECORDED','VERIFIED_RECORDING_REJECTED',
        'START_RECEIPT','RECEIPT_UNKNOWN','VERIFIED_RECEIPT_ISSUED','VERIFIED_RECEIPT_REJECTED',
        'START_SYNC','SYNC_UNKNOWN','VERIFIED_SYNCED','VERIFIED_SYNC_REJECTED'
    )),
    evidence_id uuid,
    recorded_at timestamptz NOT NULL,
    CONSTRAINT pk_pos_sale_lifecycle_events PRIMARY KEY (merchant_id, sale_key_id, event_version),
    CONSTRAINT uk_pos_sale_lifecycle_event_id UNIQUE (merchant_id, event_id),
    CONSTRAINT fk_pos_sale_lifecycle_sale_scope
        FOREIGN KEY (merchant_id, store_id, terminal_id, sale_key_id)
        REFERENCES pos_sale_idempotency_keys (merchant_id, store_id, terminal_id, id),
    CONSTRAINT ck_pos_sale_lifecycle_evidence CHECK (
        (left(event_type, 9) = 'VERIFIED_' AND evidence_id IS NOT NULL)
        OR (left(event_type, 9) <> 'VERIFIED_' AND evidence_id IS NULL)
    )
);

CREATE FUNCTION pos_block_sale_lifecycle_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Sale lifecycle journal is append-only' USING ERRCODE = '23514';
END;
$$;
CREATE TRIGGER trg_pos_sale_lifecycle_immutable
    BEFORE UPDATE OR DELETE ON pos_sale_lifecycle_events
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_sale_lifecycle_no_truncate
    BEFORE TRUNCATE ON pos_sale_lifecycle_events
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();

-- No runtime grants are added. A privileged direct INSERT is not proof of
-- provider evidence; reviewed least-privilege admission is still required.
