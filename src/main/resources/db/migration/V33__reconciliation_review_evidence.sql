-- POS-BE-056: independently attested observations, HOLD only.
-- No case closure, retry, payment, provider dispatch or runtime grants.
ALTER TABLE pos_sale_reconciliation_cases
    ADD UNIQUE (merchant_id,store_id,terminal_id,sale_key_id,id);
ALTER TABLE pos_sale_provider_reference_bindings
    ADD UNIQUE (merchant_id,store_id,terminal_id,sale_key_id,provider_kind,id);

CREATE TABLE pos_reconciliation_review_evidence (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    sale_key_id uuid NOT NULL,
    case_id uuid NOT NULL,
    requester_id uuid NOT NULL REFERENCES pos_users(id),
    reviewer_id uuid NOT NULL REFERENCES pos_users(id),
    provider_kind varchar(24) NOT NULL CHECK (provider_kind IN ('ACQUIRER','TMS')),
    binding_id uuid NOT NULL,
    evidence_sha256 varchar(64) NOT NULL CHECK (evidence_sha256 ~ '^[0-9a-f]{64}$'),
    observation varchar(24) NOT NULL,
    observed_at timestamptz NOT NULL,
    recorded_at timestamptz NOT NULL,
    disposition varchar(16) NOT NULL DEFAULT 'HOLD' CHECK (disposition='HOLD'),
    CHECK (requester_id<>reviewer_id),
    CHECK (observed_at<=recorded_at AND observed_at>=recorded_at-interval '5 minutes'),
    CHECK ((provider_kind='ACQUIRER' AND observation IN ('CAPTURED','DECLINED','PENDING'))
        OR (provider_kind='TMS' AND observation IN ('RECORDED','REJECTED','PENDING'))),
    FOREIGN KEY (merchant_id,store_id,terminal_id,sale_key_id,case_id)
        REFERENCES pos_sale_reconciliation_cases(merchant_id,store_id,terminal_id,sale_key_id,id),
    FOREIGN KEY (merchant_id,store_id,terminal_id,sale_key_id,provider_kind,binding_id)
        REFERENCES pos_sale_provider_reference_bindings(merchant_id,store_id,terminal_id,sale_key_id,provider_kind,id),
    UNIQUE (binding_id,evidence_sha256)
);
CREATE INDEX idx_pos_reconcile_evidence_case ON pos_reconciliation_review_evidence
    (merchant_id,store_id,case_id,recorded_at DESC,id);
CREATE TRIGGER trg_pos_reconcile_evidence_immutable
    BEFORE UPDATE OR DELETE ON pos_reconciliation_review_evidence
    FOR EACH ROW EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
CREATE TRIGGER trg_pos_reconcile_evidence_no_truncate
    BEFORE TRUNCATE ON pos_reconciliation_review_evidence
    FOR EACH STATEMENT EXECUTE FUNCTION pos_block_sale_lifecycle_mutation();
