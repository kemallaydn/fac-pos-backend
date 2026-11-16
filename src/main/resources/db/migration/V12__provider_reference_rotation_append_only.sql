-- POS-BE-007E: append-only V2 escrow for staged key rotation.
-- Never mutate or discard original V1 ciphertext during rewrap.
CREATE TABLE pos_sale_provider_reference_vault_versions (
    binding_id uuid NOT NULL,
    key_version smallint NOT NULL,
    merchant_id uuid NOT NULL,
    store_id uuid NOT NULL,
    terminal_id uuid NOT NULL,
    sale_key_id uuid NOT NULL,
    provider_kind varchar(24) NOT NULL,
    nonce bytea NOT NULL,
    sealed_reference bytea NOT NULL,
    created_by_user_id uuid NOT NULL REFERENCES pos_users(id),
    created_at timestamptz NOT NULL,
    PRIMARY KEY (binding_id, key_version),
    CONSTRAINT fk_pos_reference_vault_versions_verified_binding
        FOREIGN KEY (binding_id, merchant_id, store_id, terminal_id, sale_key_id, provider_kind)
        REFERENCES pos_sale_provider_reference_bindings
            (id, merchant_id, store_id, terminal_id, sale_key_id, provider_kind),
    CONSTRAINT ck_pos_reference_vault_versions_key CHECK (key_version = 2),
    CONSTRAINT ck_pos_reference_vault_versions_kind CHECK (provider_kind IN ('ACQUIRER','TMS')),
    CONSTRAINT ck_pos_reference_vault_versions_nonce CHECK (octet_length(nonce) = 12),
    CONSTRAINT ck_pos_reference_vault_versions_cipher CHECK (
        octet_length(sealed_reference) BETWEEN 17 AND 2048)
);
CREATE INDEX idx_pos_reference_vault_versions_scope
    ON pos_sale_provider_reference_vault_versions
       (merchant_id, store_id, terminal_id, sale_key_id);

-- Immutable-once-written provider evidence. A revoked/retired cryptographic
-- key must never be implemented by editing or deleting old ciphertext rows.
-- If the business needs erasure, design an audited legal-retention workflow
-- separately; this trigger must not be bypassed silently by the application.
CREATE OR REPLACE FUNCTION pos_block_provider_reference_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'Provider reference evidence is append-only'
        USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER trg_pos_reference_binding_immutable
    BEFORE UPDATE OR DELETE ON pos_sale_provider_reference_bindings
    FOR EACH ROW EXECUTE FUNCTION pos_block_provider_reference_mutation();

CREATE TRIGGER trg_pos_reference_vault_v1_immutable
    BEFORE UPDATE OR DELETE ON pos_sale_provider_reference_vault
    FOR EACH ROW EXECUTE FUNCTION pos_block_provider_reference_mutation();

CREATE TRIGGER trg_pos_reference_vault_v2_immutable
    BEFORE UPDATE OR DELETE ON pos_sale_provider_reference_vault_versions
    FOR EACH ROW EXECUTE FUNCTION pos_block_provider_reference_mutation();

-- All three tables must also have strict DB role grants in production:
-- the app's role should have no UPDATE/DELETE privileges and must not
-- own the tables or possess privileges to drop triggers.
