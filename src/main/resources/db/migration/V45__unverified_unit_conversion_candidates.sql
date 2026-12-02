-- POS-ARCH-003 B1.9b. Explicit operator-proposed ratios, never approved conversions.
-- The unit identities from V44 are proposed only; no stock/price linkage.
ALTER TABLE pos_internal_unit_definition_proposals
  ADD CONSTRAINT uk_unit_proposal_merchant_identity UNIQUE (merchant_id, id);

CREATE TABLE pos_internal_unit_conversion_candidates (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  origin_store_id uuid NOT NULL,
  lower_unit_id uuid NOT NULL,
  upper_unit_id uuid NOT NULL,
  numerator bigint NOT NULL,
  denominator bigint NOT NULL,
  proposed_by uuid NOT NULL,
  status varchar(24) NOT NULL DEFAULT 'PROPOSED_UNVERIFIED',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_unit_conversion_store FOREIGN KEY (merchant_id, origin_store_id)
    REFERENCES pos_stores(merchant_id, id),
  CONSTRAINT fk_unit_conversion_actor FOREIGN KEY (merchant_id, proposed_by)
    REFERENCES pos_merchant_memberships(merchant_id, user_id),
  CONSTRAINT fk_unit_conversion_lower FOREIGN KEY (merchant_id, lower_unit_id)
    REFERENCES pos_internal_unit_definition_proposals(merchant_id, id),
  CONSTRAINT fk_unit_conversion_upper FOREIGN KEY (merchant_id, upper_unit_id)
    REFERENCES pos_internal_unit_definition_proposals(merchant_id, id),
  CONSTRAINT uk_unit_conversion_pair UNIQUE (merchant_id, lower_unit_id, upper_unit_id),
  CONSTRAINT ck_unit_conversion_order CHECK (lower_unit_id < upper_unit_id),
  CONSTRAINT ck_unit_conversion_num CHECK (numerator BETWEEN 1 AND 1000000000000),
  CONSTRAINT ck_unit_conversion_den CHECK (denominator BETWEEN 1 AND 1000000000000),
  CONSTRAINT ck_unit_conversion_reduced CHECK (numerator > 0 AND denominator > 0),
  CONSTRAINT ck_unit_conversion_state CHECK (status = 'PROPOSED_UNVERIFIED')
);
CREATE INDEX idx_unit_conversion_history
 ON pos_internal_unit_conversion_candidates (merchant_id, created_at DESC, id DESC);
-- Service checks compatible *proposed* dimension; no inferred or activated ratios.
