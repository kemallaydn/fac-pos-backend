-- LEG-046: dormant cash receipt/change evidence. No payment authority or grants.
CREATE TABLE pos_sale_cash_confirmation_details (
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    actor_user_id uuid NOT NULL,
    sale_key_id uuid NOT NULL,
    quote_id uuid NOT NULL,
    attempt_id uuid NOT NULL,
    confirmation_version integer NOT NULL CHECK (confirmation_version BETWEEN 2 AND 60),
    confirmation_event_id uuid NOT NULL,
    received_minor bigint NOT NULL CHECK (received_minor > 0),
    applied_minor bigint NOT NULL CHECK (applied_minor > 0),
    change_minor bigint NOT NULL CHECK (change_minor >= 0),
    PRIMARY KEY (merchant_id, attempt_id),
    UNIQUE (merchant_id, confirmation_event_id),
    FOREIGN KEY (merchant_id, store_id, terminal_id, actor_user_id, sale_key_id, quote_id)
        REFERENCES pos_sale_quote_bindings
        (merchant_id, store_id, terminal_id, actor_user_id, sale_key_id, quote_id),
    FOREIGN KEY (merchant_id, sale_key_id, confirmation_version)
        REFERENCES pos_sale_tender_events (merchant_id, sale_key_id, event_version),
    CHECK (received_minor >= change_minor AND received_minor - change_minor = applied_minor)
);

CREATE FUNCTION pos_guard_cash_confirmation_detail() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pos_sale_tender_events e
        JOIN pos_sale_tender_events s
          ON s.merchant_id=e.merchant_id AND s.sale_key_id=e.sale_key_id
         AND s.store_id=e.store_id AND s.terminal_id=e.terminal_id
         AND s.actor_user_id=e.actor_user_id AND s.quote_id=e.quote_id
         AND s.attempt_id=e.attempt_id AND s.event_version<e.event_version
        WHERE e.merchant_id=NEW.merchant_id AND e.store_id=NEW.store_id
          AND e.terminal_id=NEW.terminal_id AND e.actor_user_id=NEW.actor_user_id
          AND e.sale_key_id=NEW.sale_key_id AND e.quote_id=NEW.quote_id
          AND e.event_version=NEW.confirmation_version
          AND e.event_id=NEW.confirmation_event_id AND e.attempt_id=NEW.attempt_id
          AND e.kind='CONFIRMED' AND e.amount_minor=NEW.applied_minor
          AND s.kind='START' AND s.method='CASH' AND s.amount_minor=NEW.applied_minor
    ) OR EXISTS (
        SELECT 1 FROM pos_sale_tender_events e WHERE e.merchant_id=NEW.merchant_id
          AND e.sale_key_id=NEW.sale_key_id AND e.event_version>NEW.confirmation_version
    ) OR EXISTS (
        SELECT 1 FROM pos_sale_funding_seals f WHERE f.sale_key_id=NEW.sale_key_id
    ) THEN
        RAISE EXCEPTION USING ERRCODE='23514', MESSAGE='Cash detail requires current exact cash confirmation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_cash_confirmation_detail_insert BEFORE INSERT ON pos_sale_cash_confirmation_details
    FOR EACH ROW EXECUTE FUNCTION pos_guard_cash_confirmation_detail();
CREATE TRIGGER trg_cash_confirmation_detail_immutable BEFORE UPDATE OR DELETE ON pos_sale_cash_confirmation_details
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_cash_confirmation_detail_no_truncate BEFORE TRUNCATE ON pos_sale_cash_confirmation_details
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
