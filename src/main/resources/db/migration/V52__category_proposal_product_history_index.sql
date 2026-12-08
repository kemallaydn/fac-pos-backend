-- POS-ARCH-003 B1.27: read-only, merchant+category-scoped proposal history index.
-- This does NOT publish category assignments or enable price/stock/checkout.
-- Historical V48 proposal records remain immutable PROPOSED_UNVERIFIED.
CREATE INDEX idx_internal_category_product_history
  ON pos_internal_product_category_proposals
  (merchant_id, category_id, created_at DESC, id DESC);
