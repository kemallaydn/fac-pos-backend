-- POS-BE-049: immutable server-derived review preview; no runtime grants.
CREATE TABLE pos_financial_action_review_details (
    request_id uuid PRIMARY KEY REFERENCES pos_financial_action_requests(id),
    canonical_action text NOT NULL CHECK (length(canonical_action) BETWEEN 1 AND 16384),
    currency varchar(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    minor_digits integer NOT NULL CHECK (minor_digits BETWEEN 0 AND 3),
    amount_minor bigint NOT NULL CHECK (amount_minor>=0),
    line_count integer NOT NULL CHECK (line_count BETWEEN 0 AND 500),
    quantity integer NOT NULL CHECK (quantity BETWEEN 0 AND 50000000),
    CHECK ((amount_minor=0 AND line_count=0 AND quantity=0)
        OR (amount_minor>0 AND line_count>0 AND quantity>=line_count))
);
CREATE INDEX idx_pos_financial_pending_review
    ON pos_financial_action_requests (merchant_id,store_id,requested_at DESC,id DESC);
CREATE TRIGGER trg_pos_financial_review_immutable BEFORE UPDATE OR DELETE ON pos_financial_action_review_details
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_financial_review_no_truncate BEFORE TRUNCATE ON pos_financial_action_review_details
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
