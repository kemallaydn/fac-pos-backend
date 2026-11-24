-- POS-BE-050: immutable negative decision; no provider or monetary side effect.
CREATE TABLE pos_financial_action_rejections (
    request_id uuid PRIMARY KEY,
    requester_id uuid NOT NULL,
    rejector_id uuid NOT NULL REFERENCES pos_users(id),
    rejected_at timestamptz NOT NULL,
    FOREIGN KEY (request_id,requester_id) REFERENCES pos_financial_action_requests(id,requester_id),
    CHECK (requester_id<>rejector_id)
);
CREATE TRIGGER trg_pos_financial_rejection_immutable BEFORE UPDATE OR DELETE ON pos_financial_action_rejections
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_financial_rejection_no_truncate BEFORE TRUNCATE ON pos_financial_action_rejections
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
-- Both decision writers lock the same request row. Also enforce exclusion for direct SQL writers.
CREATE FUNCTION pos_guard_financial_decision() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM 1 FROM pos_financial_action_requests WHERE id=NEW.request_id FOR UPDATE;
    IF TG_TABLE_NAME='pos_financial_action_approvals' THEN
        IF EXISTS (SELECT 1 FROM pos_financial_action_rejections WHERE request_id=NEW.request_id) THEN
            RAISE EXCEPTION 'Financial request already rejected' USING ERRCODE='23514';
        END IF;
    ELSE
        IF EXISTS (SELECT 1 FROM pos_financial_action_approvals WHERE request_id=NEW.request_id) THEN
            RAISE EXCEPTION 'Financial request already approved' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_pos_financial_approval_exclusive BEFORE INSERT ON pos_financial_action_approvals
    FOR EACH ROW EXECUTE FUNCTION pos_guard_financial_decision();
CREATE TRIGGER trg_pos_financial_rejection_exclusive BEFORE INSERT ON pos_financial_action_rejections
    FOR EACH ROW EXECUTE FUNCTION pos_guard_financial_decision();
