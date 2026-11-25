-- POS-BE-059: review acknowledgment or rejection, never financial resolution.
ALTER TABLE pos_reconciliation_review_requests
    ADD UNIQUE (id,requester_id,requested_at,expires_at);
CREATE TABLE pos_reconciliation_review_decisions (
    request_id uuid PRIMARY KEY,
    requester_id uuid NOT NULL,
    reviewer_id uuid NOT NULL REFERENCES pos_users(id),
    requested_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    decision varchar(24) NOT NULL CHECK (decision IN ('APPROVE_HOLD','REJECT')),
    decided_at timestamptz NOT NULL,
    CHECK (requester_id<>reviewer_id),
    CHECK (decided_at>=requested_at AND decided_at<expires_at),
    FOREIGN KEY (request_id,requester_id,requested_at,expires_at)
        REFERENCES pos_reconciliation_review_requests(id,requester_id,requested_at,expires_at)
);
CREATE TRIGGER trg_pos_reconcile_decision_immutable BEFORE UPDATE OR DELETE ON pos_reconciliation_review_decisions
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_reconcile_decision_no_truncate BEFORE TRUNCATE ON pos_reconciliation_review_decisions
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
-- One row per request enforces mutually exclusive decisions even for direct SQL.
-- No runtime grants or case/financial state changes.
