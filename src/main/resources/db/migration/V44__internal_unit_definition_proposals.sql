-- POS-ARCH-003 B1.9a. INTERNAL unit metadata is PROPOSED_UNVERIFIED only.
-- No assumed KG/G/L/mL conversion, approved dimensions, pricing or stock.
CREATE TABLE pos_internal_unit_definition_proposals (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL REFERENCES pos_merchants(id),
  origin_store_id uuid NOT NULL,
  unit_code varchar(16) NOT NULL,
  dimension varchar(12) NOT NULL,
  proposed_fractional_digits integer NOT NULL,
  proposed_by uuid NOT NULL,
  status varchar(24) NOT NULL DEFAULT 'PROPOSED_UNVERIFIED',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_internal_unit_proposal_store_scope
    FOREIGN KEY (merchant_id, origin_store_id)
    REFERENCES pos_stores (merchant_id, id),
  CONSTRAINT fk_internal_unit_proposal_member_scope
    FOREIGN KEY (merchant_id, proposed_by)
    REFERENCES pos_merchant_memberships (merchant_id, user_id),
  CONSTRAINT uk_internal_unit_proposal_merchant_code
    UNIQUE (merchant_id, unit_code),
  CONSTRAINT ck_internal_unit_proposal_code
    CHECK (unit_code ~ '^[A-Z][A-Z0-9_-]{0,15}$'),
  CONSTRAINT ck_internal_unit_proposal_dimension
    CHECK (dimension IN ('COUNT','MASS','VOLUME')),
  CONSTRAINT ck_internal_unit_proposal_digits
    CHECK (proposed_fractional_digits BETWEEN 0 AND 6),
  CONSTRAINT ck_internal_unit_proposal_status
    CHECK (status = 'PROPOSED_UNVERIFIED')
);
CREATE INDEX idx_internal_unit_proposal_history
  ON pos_internal_unit_definition_proposals (merchant_id, created_at DESC, id DESC);

-- Append-only service and runtime read-only role; no price/stock/quote FK.
-- Code/dimension/precision are proposals and not regulatory unit authority.
