-- POS-BE-048: immutable request and single-use approval result, no runtime grants.
CREATE TABLE pos_financial_action_requests (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    original_actor_id uuid NOT NULL,
    sale_key_id uuid NOT NULL,
    quote_id uuid NOT NULL,
    requester_id uuid NOT NULL REFERENCES pos_users(id),
    action_kind varchar(24) NOT NULL CHECK (action_kind IN ('LOCAL_CANCEL','ITEM_REFUND')),
    command_sha256 varchar(64) NOT NULL CHECK (command_sha256 ~ '^[0-9a-f]{64}$'),
    requested_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL CHECK (expires_at>requested_at),
    UNIQUE (id,requester_id),
    FOREIGN KEY (merchant_id,store_id,terminal_id,original_actor_id,sale_key_id,quote_id)
        REFERENCES pos_sale_quote_bindings
        (merchant_id,store_id,terminal_id,actor_user_id,sale_key_id,quote_id)
);
CREATE TABLE pos_financial_action_approvals (
    request_id uuid PRIMARY KEY,
    requester_id uuid NOT NULL,
    approver_id uuid NOT NULL REFERENCES pos_users(id),
    approved_at timestamptz NOT NULL,
    FOREIGN KEY (request_id,requester_id) REFERENCES pos_financial_action_requests(id,requester_id),
    CHECK (requester_id<>approver_id)
);
CREATE TRIGGER trg_pos_financial_request_immutable BEFORE UPDATE OR DELETE ON pos_financial_action_requests
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_financial_request_no_truncate BEFORE TRUNCATE ON pos_financial_action_requests
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_financial_approval_immutable BEFORE UPDATE OR DELETE ON pos_financial_action_approvals
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_financial_approval_no_truncate BEFORE TRUNCATE ON pos_financial_action_approvals
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
