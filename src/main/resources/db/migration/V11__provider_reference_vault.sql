-- POS-BE-007D: encrypted provider reference escrow for future READ-ONLY inquiries.
-- Not a payment command, evidence verifier, outbox worker or vendor integration.
-- Only verified V10 bindings can be escrowed; no plaintext reference column.
ALTER TABLE pos_sale_provider_reference_bindings
  ADD CONSTRAINT uk_pos_reference_binding_scoped_kind
  UNIQUE (id, merchant_id, store_id, terminal_id, sale_key_id, provider_kind);

CREATE TABLE pos_sale_provider_reference_vault (
  binding_id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  terminal_id uuid NOT NULL,
  sale_key_id uuid NOT NULL,
  provider_kind varchar(24) NOT NULL,
  key_version smallint NOT NULL,
  nonce bytea NOT NULL,
  sealed_reference bytea NOT NULL,
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_pos_reference_vault_verified_binding
    FOREIGN KEY (binding_id, merchant_id, store_id, terminal_id, sale_key_id, provider_kind)
    REFERENCES pos_sale_provider_reference_bindings
      (id, merchant_id, store_id, terminal_id, sale_key_id, provider_kind),
  CONSTRAINT ck_pos_reference_vault_version CHECK (key_version = 1),
  CONSTRAINT ck_pos_reference_vault_nonce CHECK (octet_length(nonce) = 12),
  CONSTRAINT ck_pos_reference_vault_sealed CHECK (
    octet_length(sealed_reference) BETWEEN 17 AND 2048
  ),
  CONSTRAINT ck_pos_reference_vault_kind CHECK (provider_kind IN ('ACQUIRER', 'TMS'))
);
CREATE INDEX idx_pos_reference_vault_tenant
  ON pos_sale_provider_reference_vault
     (merchant_id, store_id, terminal_id, sale_key_id);

-- AAD authenticates immutable scope, issuer and reference HMAC against the
-- parent binding row. Envelope is AES-256-GCM with fresh 96-bit nonce and
-- externally managed versioned key; DB cannot decrypt without server secret.
-- Zero retention changes; the ciphertext must not be logged or returned by API.
