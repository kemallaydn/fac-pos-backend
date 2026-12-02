-- POS-ARCH-003 B1.6: unapproved INTERNAL DRAFT price data, NOT a sellable price.
-- Existing V1 store and V36 product have UNIQUE (merchant_id,id) tenant keys.
-- No published/active pricing or tax/rounding authority exists in this schema.
CREATE TABLE pos_internal_price_drafts (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  product_id uuid NOT NULL,
  currency_code varchar(3) NOT NULL,
  minor_digits integer NOT NULL,
  unit_price_minor bigint NOT NULL,
  state varchar(12) NOT NULL DEFAULT 'DRAFT',
  row_version bigint NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  CONSTRAINT fk_internal_price_draft_store_tenant
    FOREIGN KEY (merchant_id, store_id) REFERENCES pos_stores (merchant_id, id),
  CONSTRAINT fk_internal_price_draft_product_tenant
    FOREIGN KEY (merchant_id, product_id) REFERENCES pos_internal_catalog_products (merchant_id, id),
  CONSTRAINT uk_internal_price_draft_scope UNIQUE
    (merchant_id, store_id, product_id, currency_code),
  CONSTRAINT ck_internal_price_draft_currency
    CHECK (currency_code ~ '^[A-Z]{3}$'),
  CONSTRAINT ck_internal_price_draft_scale CHECK (minor_digits BETWEEN 0 AND 3),
  CONSTRAINT ck_internal_price_draft_positive CHECK (unit_price_minor > 0),
  CONSTRAINT ck_internal_price_draft_state CHECK (state = 'DRAFT'),
  CONSTRAINT ck_internal_price_draft_version CHECK (row_version >= 0),
  CONSTRAINT ck_internal_price_draft_dates CHECK (updated_at >= created_at)
);
CREATE INDEX idx_internal_price_draft_store
  ON pos_internal_price_drafts (merchant_id, store_id, state);
-- A future approval/publish migration must separately version currency/tax/units,
-- effective intervals, price evidence and a server quote issuer.
