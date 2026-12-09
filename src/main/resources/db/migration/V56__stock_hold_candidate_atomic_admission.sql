-- POS-ARCH-003: PostgreSQL concurrency proof ONLY.
-- No approved opening stock, stock balance publication, reservation API,
-- actual inventory ledger or production merchant authorization is supplied.
-- Runtime does NOT register a bean/writer; only synthetic test fixtures seed
-- this candidate balance, and it MUST NOT be used to admit a real sale.
CREATE TABLE pos_internal_stock_hold_candidate_balances (
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  product_id uuid NOT NULL,
  unit_id uuid NOT NULL,
  on_hand_atoms bigint NOT NULL DEFAULT 0,
  reserved_atoms bigint NOT NULL DEFAULT 0,
  version bigint NOT NULL DEFAULT 0,
  authority varchar(32) NOT NULL DEFAULT 'SIMULATION_ONLY_UNVERIFIED',
  PRIMARY KEY (merchant_id, store_id, product_id, unit_id),
  CONSTRAINT fk_stock_hold_candidate_store_scope
    FOREIGN KEY (merchant_id, store_id) REFERENCES pos_stores (merchant_id, id),
  CONSTRAINT fk_stock_hold_candidate_product_scope
    FOREIGN KEY (merchant_id, product_id)
    REFERENCES pos_internal_catalog_products (merchant_id, id),
  CONSTRAINT ck_stock_hold_candidate_balance
    CHECK (on_hand_atoms BETWEEN 0 AND 1000000000000
      AND reserved_atoms BETWEEN 0 AND on_hand_atoms
      AND version BETWEEN 0 AND 1000000000000),
  CONSTRAINT ck_stock_hold_candidate_unverified
    CHECK (authority = 'SIMULATION_ONLY_UNVERIFIED')
);

-- A request UUID fences all retries across backend instances and restarts.
-- A hold UUID cannot be reused by another request. PENDING is never
-- committed by the candidate JDBC implementation, only a final outcome.
CREATE TABLE pos_internal_stock_hold_candidate_receipts (
  request_id uuid PRIMARY KEY,
  hold_id uuid NOT NULL UNIQUE,
  merchant_id uuid NOT NULL,
  store_id uuid NOT NULL,
  product_id uuid NOT NULL,
  unit_id uuid NOT NULL,
  requested_atoms bigint NOT NULL,
  outcome varchar(24) NOT NULL,
  authority varchar(32) NOT NULL DEFAULT 'SIMULATION_ONLY_UNVERIFIED',
  created_at timestamptz NOT NULL,
  CONSTRAINT fk_stock_hold_candidate_balance_scope
    FOREIGN KEY (merchant_id, store_id, product_id, unit_id)
    REFERENCES pos_internal_stock_hold_candidate_balances
      (merchant_id, store_id, product_id, unit_id),
  CONSTRAINT ck_stock_hold_candidate_request_quantity
    CHECK (requested_atoms BETWEEN 1 AND 1000000000000),
  CONSTRAINT ck_stock_hold_candidate_outcome
    CHECK (outcome IN ('PENDING', 'HELD', 'INSUFFICIENT')),
  CONSTRAINT ck_stock_hold_candidate_receipt_unverified
    CHECK (authority = 'SIMULATION_ONLY_UNVERIFIED')
);

CREATE INDEX idx_stock_hold_candidate_receipts_scope
  ON pos_internal_stock_hold_candidate_receipts
  (merchant_id, store_id, product_id, unit_id, created_at DESC);

-- This migration does not insert a stock balance, grant any application
-- endpoint or elevate PROPOSED_UNVERIFIED units into official units.
-- Releasing or fulfilling a hold needs a separate approved, transactional,
-- idempotent design before linking a quote, checkout or PSP.
