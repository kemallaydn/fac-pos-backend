-- POS-BE-022: read-only OWNER audit keyset support.
-- Nonfinancial existing V3 audit records only; no extra columns, grants or writes.
-- Match WHERE merchant_id = ? ORDER BY created_at DESC, id DESC LIMIT 1..51.
-- Actions remain allowlisted at query time; never index secret approval references.
CREATE INDEX idx_pos_audit_merchant_created_id
    ON pos_audit_events (merchant_id, created_at DESC, id DESC);
