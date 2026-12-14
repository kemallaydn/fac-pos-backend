-- Read-only historical observation path; no stock or sale authority.
-- Keep V47 store history index for unfiltered reads. This additional index
-- matches exact authorized merchant/store/product/unit/status predicates and
-- descending chronological/UUID tie-break pagination from backend PR #302.
CREATE INDEX idx_internal_stock_count_dimension_history
  ON pos_internal_stock_count_proposals
    (merchant_id, store_id, product_id, unit_proposal_id, status, created_at DESC, id DESC);
