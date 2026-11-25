-- POS-BE-058: request review of one archived observation, not authority to release.
ALTER TABLE pos_reconciliation_review_evidence
    ADD UNIQUE (merchant_id,store_id,terminal_id,sale_key_id,case_id,id);
CREATE TABLE pos_reconciliation_review_requests (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    sale_key_id uuid NOT NULL,
    case_id uuid NOT NULL,
    evidence_id uuid NOT NULL,
    requester_id uuid NOT NULL REFERENCES pos_users(id),
    requested_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    requested_disposition varchar(16) NOT NULL DEFAULT 'HOLD' CHECK (requested_disposition='HOLD'),
    CHECK (expires_at=requested_at+interval '5 minutes'),
    FOREIGN KEY (merchant_id,store_id,terminal_id,sale_key_id,case_id,evidence_id)
        REFERENCES pos_reconciliation_review_evidence(merchant_id,store_id,terminal_id,sale_key_id,case_id,id),
    UNIQUE (evidence_id,requester_id)
);
CREATE INDEX idx_pos_reconcile_review_requests ON pos_reconciliation_review_requests
    (merchant_id,store_id,case_id,requested_at DESC,id DESC);
CREATE TRIGGER trg_pos_reconcile_request_immutable BEFORE UPDATE OR DELETE ON pos_reconciliation_review_requests
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_reconcile_request_no_truncate BEFORE TRUNCATE ON pos_reconciliation_review_requests
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
-- No production grants, no case state changes.
