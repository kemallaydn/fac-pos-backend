-- POS-ARCH-003 B1.11: INTERNAL merchant-wide category labels and product
-- associations as historical, UNVERIFIED proposals only. No live catalog
-- routing, price, tax, unit, stock, quote or sale authority.
CREATE TABLE pos_internal_category_proposals (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL REFERENCES pos_merchants(id),
  origin_store_id uuid NOT NULL,
  category_code varchar(32) NOT NULL,
  display_name varchar(120) NOT NULL,
  proposed_by uuid NOT NULL,
  status varchar(24) NOT NULL DEFAULT 'PROPOSED_UNVERIFIED',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_category_proposal_store FOREIGN KEY (merchant_id, origin_store_id)
    REFERENCES pos_stores(merchant_id, id),
  CONSTRAINT fk_category_proposal_actor FOREIGN KEY (merchant_id, proposed_by)
    REFERENCES pos_merchant_memberships(merchant_id, user_id),
  CONSTRAINT uk_category_proposal_merchant_id UNIQUE (merchant_id, id),
  CONSTRAINT uk_category_proposal_code UNIQUE (merchant_id, category_code),
  CONSTRAINT ck_category_proposal_code
    CHECK (category_code ~ '^[A-Z][A-Z0-9_-]{0,31}$'),
  CONSTRAINT ck_category_proposal_name
    CHECK (length(display_name) BETWEEN 1 AND 120
      AND display_name = btrim(display_name)
      AND display_name !~ '[[:cntrl:]]'),
  CONSTRAINT ck_category_proposal_status CHECK (status = 'PROPOSED_UNVERIFIED')
);
CREATE INDEX idx_internal_category_proposals_history
  ON pos_internal_category_proposals (merchant_id, created_at DESC, id DESC);

-- Proposals are merchant-wide, not store inventory. origin_store_id records
-- the submitting store; any authorized manager of the same merchant can read.
CREATE TABLE pos_internal_product_category_proposals (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  origin_store_id uuid NOT NULL,
  product_id uuid NOT NULL,
  category_id uuid NOT NULL,
  proposed_by uuid NOT NULL,
  status varchar(24) NOT NULL DEFAULT 'PROPOSED_UNVERIFIED',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_product_category_store FOREIGN KEY (merchant_id, origin_store_id)
    REFERENCES pos_stores(merchant_id, id),
  CONSTRAINT fk_product_category_product FOREIGN KEY (merchant_id, product_id)
    REFERENCES pos_internal_catalog_products(merchant_id, id),
  CONSTRAINT fk_product_category_category FOREIGN KEY (merchant_id, category_id)
    REFERENCES pos_internal_category_proposals(merchant_id, id),
  CONSTRAINT fk_product_category_actor FOREIGN KEY (merchant_id, proposed_by)
    REFERENCES pos_merchant_memberships(merchant_id, user_id),
  CONSTRAINT uk_product_category_proposal UNIQUE (merchant_id, product_id, category_id),
  CONSTRAINT ck_product_category_proposal_status CHECK (status = 'PROPOSED_UNVERIFIED')
);
CREATE INDEX idx_internal_product_category_history
  ON pos_internal_product_category_proposals
  (merchant_id, product_id, created_at DESC, id DESC);
-- No triggers or joins to checkout/stock. A candidate category is NOT
-- automatically a verified product classification.
