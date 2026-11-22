-- POS-BE-018. NON-MONETARY PRODUCT IDENTITY DRAFT ONLY.
-- Not a sale, stock reservation, PMS price quote, payment, invoice or fiscal receipt.
CREATE TABLE pos_identity_drafts (
  id uuid PRIMARY KEY,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  terminal_id uuid NOT NULL,
  created_by_user_id uuid NOT NULL REFERENCES pos_users(id),
  items_json jsonb NOT NULL,
  version integer NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  CONSTRAINT fk_pos_identity_draft_terminal
    FOREIGN KEY (merchant_id, store_id, terminal_id)
    REFERENCES pos_terminals (merchant_id, store_id, id),
  CONSTRAINT ck_pos_identity_draft_items CHECK (
    jsonb_typeof(items_json) = 'array'
    AND jsonb_array_length(items_json) BETWEEN 1 AND 80
  ),
  CONSTRAINT ck_pos_identity_draft_version CHECK (version >= 1),
  CONSTRAINT ck_pos_identity_draft_timestamps CHECK (updated_at >= created_at)
);
CREATE INDEX idx_pos_identity_drafts_actor_scope
  ON pos_identity_drafts (merchant_id, store_id, created_by_user_id, updated_at DESC);
-- Do not convert this table into a payment source: item values are supplied by
-- the operator and only contain unpriced display metadata and unit quantities.
