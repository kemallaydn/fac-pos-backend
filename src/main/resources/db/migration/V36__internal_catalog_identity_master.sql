-- POS-ARCH-003 B1.1: INTERNAL identity ONLY. No price, stock, VAT or payment.
-- Product master is merchant-wide; store-level money/availability is future.
CREATE TABLE pos_internal_catalog_products (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL REFERENCES pos_merchants(id),
  sku varchar(64) NOT NULL,
  description varchar(200) NOT NULL,
  active boolean NOT NULL DEFAULT true,
  row_version bigint NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  CONSTRAINT uk_pos_internal_product_merchant_id UNIQUE (merchant_id, id),
  CONSTRAINT uk_pos_internal_product_merchant_sku UNIQUE (merchant_id, sku),
  CONSTRAINT ck_pos_internal_product_sku CHECK (sku ~ '^[A-Za-z0-9._-]{1,64}$'),
  CONSTRAINT ck_pos_internal_product_description CHECK (
    length(btrim(description)) > 0 AND description = btrim(description)
  ),
  CONSTRAINT ck_pos_internal_product_version CHECK (row_version >= 0),
  CONSTRAINT ck_pos_internal_product_dates CHECK (updated_at >= created_at)
);
CREATE INDEX idx_pos_internal_product_active ON pos_internal_catalog_products (merchant_id, active);

CREATE TABLE pos_internal_catalog_barcodes (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  product_id uuid NOT NULL,
  barcode varchar(64) NOT NULL,
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_pos_internal_barcode_product_tenant
    FOREIGN KEY (merchant_id, product_id)
    REFERENCES pos_internal_catalog_products (merchant_id, id),
  CONSTRAINT uk_pos_internal_barcode_merchant_code UNIQUE (merchant_id, barcode),
  CONSTRAINT ck_pos_internal_barcode CHECK (barcode ~ '^[A-Za-z0-9._-]{1,64}$')
);
CREATE INDEX idx_pos_internal_barcode_product ON pos_internal_catalog_barcodes (merchant_id, product_id);
-- Leading zeros and case remain exact; no inferred unit, stock or money.
