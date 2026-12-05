-- POS-ARCH-003 B3.1: VERSIONED SOURCE PROPOSALS, NOT ACTIVE POLICIES.
-- Runtime does not select or apply these rows. No provider credentials,
-- quote/stock authorizations, source switching, or financial writes.
CREATE TABLE pos_source_policy_proposals (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  capability varchar(24) NOT NULL,
  source_type varchar(8) NOT NULL,
  provider_key varchar(40),
  proposed_version bigint NOT NULL,
  effective_from timestamptz NOT NULL,
  effective_until timestamptz NOT NULL,
  proposed_by uuid NOT NULL,
  status varchar(24) NOT NULL DEFAULT 'PROPOSED_UNVERIFIED',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_source_policy_store FOREIGN KEY (merchant_id, store_id)
    REFERENCES pos_stores(merchant_id, id),
  CONSTRAINT fk_source_policy_actor FOREIGN KEY (merchant_id, proposed_by)
    REFERENCES pos_merchant_memberships(merchant_id, user_id),
  CONSTRAINT uk_source_policy_proposal_version
    UNIQUE (merchant_id, store_id, capability, proposed_version),
  CONSTRAINT ck_source_policy_capability CHECK
    (capability IN ('CATALOG_IDENTITY','UNIT_DEFINITION','PRICE_QUOTE','INVENTORY')),
  CONSTRAINT ck_source_policy_source CHECK
    ((source_type = 'INTERNAL' AND provider_key IS NULL)
    OR (source_type = 'EXTERNAL' AND provider_key IS NOT NULL
      AND provider_key ~ '^[a-z][a-z0-9_-]{0,39}$')),
  CONSTRAINT ck_source_policy_version CHECK (proposed_version BETWEEN 1 AND 1000000000),
  CONSTRAINT ck_source_policy_interval CHECK (effective_until > effective_from),
  CONSTRAINT ck_source_policy_unverified CHECK (status = 'PROPOSED_UNVERIFIED')
);
CREATE INDEX idx_source_policy_proposal_history
  ON pos_source_policy_proposals
  (merchant_id, store_id, capability, created_at DESC, id DESC);
-- Overlapping proposals intentionally do NOT resolve to a winner:
-- admission, compare-and-swap, provider readiness and active source routing
-- must be implemented separately with stronger approval/switch safeguards.
