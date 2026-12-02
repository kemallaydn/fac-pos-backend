-- POS-ARCH-003 B1.8a. Immutable UNAPPROVED review proposals, never active prices.
-- The migrator, NOT the production application DB user, owns this schema change.
-- A composite parent key ensures a proposal cannot point across merchant/store boundaries.
ALTER TABLE pos_internal_price_drafts
  ADD CONSTRAINT uk_internal_price_draft_review_parent
  UNIQUE (merchant_id, store_id, id);

CREATE TABLE pos_internal_price_review_proposals (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  draft_id uuid NOT NULL,
  draft_version bigint NOT NULL,
  unit_price_minor bigint NOT NULL,
  currency_code varchar(3) NOT NULL,
  minor_digits integer NOT NULL,
  unit_code varchar(16) NOT NULL,
  tax_treatment varchar(12) NOT NULL,
  tax_rounding varchar(12) NOT NULL,
  tax_basis_points integer NOT NULL,
  proposed_valid_from timestamptz NOT NULL,
  proposed_valid_until timestamptz NOT NULL,
  state varchar(12) NOT NULL DEFAULT 'PROPOSED',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_price_review_draft_scope
    FOREIGN KEY (merchant_id, store_id, draft_id)
    REFERENCES pos_internal_price_drafts (merchant_id, store_id, id),
  CONSTRAINT ck_price_review_draft_version CHECK (draft_version >= 0),
  CONSTRAINT ck_price_review_amount CHECK (unit_price_minor > 0),
  CONSTRAINT ck_price_review_currency CHECK (currency_code ~ '^[A-Z]{3}$'),
  CONSTRAINT ck_price_review_scale CHECK (minor_digits BETWEEN 0 AND 3),
  CONSTRAINT ck_price_review_unit CHECK (unit_code ~ '^[A-Z][A-Z0-9_]{0,15}$'),
  CONSTRAINT ck_price_review_tax_basis CHECK (tax_basis_points BETWEEN 0 AND 10000),
  CONSTRAINT ck_price_review_treatment
    CHECK (tax_treatment IN ('INCLUDED','EXCLUDED')),
  CONSTRAINT ck_price_review_rounding
    CHECK (tax_rounding IN ('HALF_UP','HALF_EVEN','DOWN')),
  CONSTRAINT ck_price_review_window
    CHECK (proposed_valid_until > proposed_valid_from),
  CONSTRAINT ck_price_review_state CHECK (state = 'PROPOSED')
);

CREATE INDEX idx_price_review_tenant_draft
  ON pos_internal_price_review_proposals (merchant_id, store_id, draft_id, created_at);

-- NO effective/current/published pricing object, FK to checkout, approval, or trigger.
-- Draft amount/version, tax, unit and proposed validity are snapshots, not authority.
