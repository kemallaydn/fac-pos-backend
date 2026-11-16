-- POS-BE-007C: minimal, provider-VERIFIED reference binding only.
-- Never stores raw provider references, PAN/CVV, secrets or provider JSON.
-- No acquiring/TMS action is performed by creating this record.
CREATE TABLE pos_sale_provider_reference_bindings (
    id uuid PRIMARY KEY,
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    sale_key_id uuid NOT NULL,
    provider_kind varchar(24) NOT NULL,
    provider_issuer varchar(100) NOT NULL,
    reference_hmac_sha256 varchar(64) NOT NULL,
    evidence_sha256 varchar(64) NOT NULL,
    verified_at timestamptz NOT NULL,
    registered_by_user_id uuid NOT NULL REFERENCES pos_users(id),
    created_at timestamptz NOT NULL,
    CONSTRAINT fk_pos_provider_reference_sale_scope
        FOREIGN KEY (merchant_id, store_id, terminal_id, sale_key_id)
        REFERENCES pos_sale_idempotency_keys (merchant_id, store_id, terminal_id, id),
    CONSTRAINT uk_pos_provider_reference_sale_kind
        UNIQUE (merchant_id, sale_key_id, provider_kind),
    CONSTRAINT uk_pos_provider_reference_issuer_digest
        UNIQUE (merchant_id, provider_kind, provider_issuer, reference_hmac_sha256),
    CONSTRAINT ck_pos_provider_reference_kind CHECK (provider_kind IN ('ACQUIRER','TMS')),
    CONSTRAINT ck_pos_provider_reference_issuer CHECK (
        provider_issuer ~ '^[A-Za-z0-9._:-]{1,100}$'
    ),
    CONSTRAINT ck_pos_provider_reference_digest CHECK (
        reference_hmac_sha256 ~ '^[0-9a-f]{64}$'
        AND evidence_sha256 ~ '^[0-9a-f]{64}$'
    ),
    CONSTRAINT ck_pos_provider_reference_time CHECK (verified_at <= created_at)
);
CREATE INDEX idx_pos_provider_reference_scope
    ON pos_sale_provider_reference_bindings
       (merchant_id, store_id, terminal_id, sale_key_id);

-- The reference itself is deliberately NOT persisted. This is an immutable
-- correlation/evidence anchor, not a provider-query credential vault.
-- A future real lookup adapter needs independently approved secure reference
-- retrieval and provider query authentication.
