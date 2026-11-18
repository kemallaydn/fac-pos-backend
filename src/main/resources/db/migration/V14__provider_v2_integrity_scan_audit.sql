-- POS-BE-007I: append-only, non-sensitive access events for global V2 scans.
-- No raw identity, provider ID, plaintext/ciphertext or vendor response.
CREATE TABLE pos_provider_v2_integrity_audit_events (
    id uuid PRIMARY KEY,
    scan_id uuid NOT NULL,
    actor_hmac_sha256 varchar(64) NOT NULL,
    identity_verified boolean NOT NULL,
    cursor_hmac_sha256 varchar(64),
    outcome varchar(16) NOT NULL,
    page_size smallint NOT NULL,
    examined smallint NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT ck_pos_v2_audit_actor_hmac CHECK (actor_hmac_sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_pos_v2_audit_cursor_hmac CHECK (
        cursor_hmac_sha256 IS NULL OR cursor_hmac_sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_pos_v2_audit_outcome CHECK (
        outcome IN ('DENIED', 'STARTED', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT ck_pos_v2_audit_page CHECK (
        page_size BETWEEN 1 AND 100 AND examined >= 0 AND examined <= page_size),
    CONSTRAINT ck_pos_v2_audit_identity CHECK (
        (outcome = 'DENIED' AND identity_verified = false)
        OR (outcome <> 'DENIED' AND identity_verified = true)),
    CONSTRAINT uk_pos_v2_audit_scan_outcome UNIQUE (scan_id, outcome)
);
CREATE INDEX idx_pos_v2_audit_event_time
    ON pos_provider_v2_integrity_audit_events (created_at DESC, scan_id);

-- Exactly one terminal outcome per scan, even if different workers race.
-- STARTED and one terminal event may coexist; SUCCEEDED and FAILED (or
-- DENIED and another terminal status) may NEVER coexist.
CREATE UNIQUE INDEX uk_pos_v2_audit_single_terminal_outcome
    ON pos_provider_v2_integrity_audit_events (scan_id)
    WHERE outcome IN ('DENIED', 'SUCCEEDED', 'FAILED');

-- Reuse the verified-evidence append-only blocker from Flyway V12.
CREATE TRIGGER trg_pos_v2_audit_events_immutable
    BEFORE UPDATE OR DELETE ON pos_provider_v2_integrity_audit_events
    FOR EACH ROW EXECUTE FUNCTION pos_block_provider_reference_mutation();

-- Real deployment must separate migration owner from the application role:
-- allow INSERT-only + narrowly scoped SELECT. No UPDATE/DELETE/TRUNCATE/DDL.
-- A privileged DBA can still disable a trigger: off-DB append-only log
-- replication and KMS-managed signing are additional production blockers.
