-- Nonmonetary identity draft read path only. No data or authority change.
-- Retain V16's existing index; this additive index matches the complete
-- authorized scope and descending timestamp/UUID tie-break used by history.
CREATE INDEX idx_pos_identity_drafts_owner_terminal_history
  ON pos_identity_drafts
    (merchant_id, store_id, terminal_id, created_by_user_id, updated_at DESC, id DESC);
