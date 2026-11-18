-- POS-BE-007G: an optional, database-enforced one-way V1 write fence.
-- The migration DOES NOT activate the fence. No key is deleted/rotated.
CREATE TABLE pos_provider_reference_write_policy (
    singleton_id smallint PRIMARY KEY,
    v1_writes_allowed boolean NOT NULL,
    change_ticket varchar(128) NOT NULL,
    changed_at timestamptz NOT NULL,
    CONSTRAINT ck_pos_provider_reference_write_policy_singleton CHECK (singleton_id = 1),
    CONSTRAINT ck_pos_provider_reference_write_policy_ticket CHECK (
        length(btrim(change_ticket)) BETWEEN 8 AND 128
    )
);

INSERT INTO pos_provider_reference_write_policy
    (singleton_id, v1_writes_allowed, change_ticket, changed_at)
VALUES (1, true, 'FLYWAY_V13_DEFAULT_OPEN', now());

-- An INSERT holds a SHARE lock on the policy row until its transaction ends.
-- Closing the fence requires an UPDATE lock on that same row. This blocks
-- races with in-flight V1 writers, including stale application deployments.
CREATE OR REPLACE FUNCTION pos_enforce_provider_v1_write_policy()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE allowed boolean;
BEGIN
    SELECT v1_writes_allowed INTO allowed
      FROM pos_provider_reference_write_policy WHERE singleton_id = 1
      FOR SHARE;
    IF allowed IS DISTINCT FROM true THEN
        RAISE EXCEPTION 'V1 provider reference writes are disabled'
            USING ERRCODE = '55000';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_pos_vault_v1_insert_fence
    BEFORE INSERT ON pos_sale_provider_reference_vault
    FOR EACH ROW EXECUTE FUNCTION pos_enforce_provider_v1_write_policy();

-- Security-controlled manual cutover only. An independent operator should
-- apply the change after full inventory, release rollout and backups.
-- Disallow disabling the fence while even one V1-only reference exists.
-- Once closed, this policy cannot be reopened by application SQL.
CREATE OR REPLACE FUNCTION pos_validate_provider_v1_fence_change()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.singleton_id <> OLD.singleton_id THEN
        RAISE EXCEPTION 'Provider write policy singleton cannot change'
            USING ERRCODE = '55000';
    END IF;
    IF OLD.v1_writes_allowed = false AND NEW.v1_writes_allowed = true THEN
        RAISE EXCEPTION 'V1 provider write fence cannot be reopened'
            USING ERRCODE = '55000';
    END IF;
    IF NEW.v1_writes_allowed = false AND OLD.v1_writes_allowed = true THEN
        IF EXISTS (
            SELECT 1
            FROM pos_sale_provider_reference_vault v1
            WHERE NOT EXISTS (
                SELECT 1 FROM pos_sale_provider_reference_vault_versions v2
                WHERE v2.binding_id = v1.binding_id AND v2.key_version = 2
            )
        ) THEN
            RAISE EXCEPTION 'V1-only provider references must be rewrapped before closing fence'
                USING ERRCODE = '55000';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_pos_v1_write_policy_validate_update
    BEFORE UPDATE ON pos_provider_reference_write_policy
    FOR EACH ROW EXECUTE FUNCTION pos_validate_provider_v1_fence_change();

CREATE OR REPLACE FUNCTION pos_block_provider_write_policy_delete()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Provider reference write policy cannot be deleted'
        USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER trg_pos_v1_write_policy_no_delete
    BEFORE DELETE ON pos_provider_reference_write_policy
    FOR EACH ROW EXECUTE FUNCTION pos_block_provider_write_policy_delete();

-- Production DDL controls still required:
-- - migration role owns the schema; application role has only SELECT on
--   policy and NO UPDATE/DELETE/TRUNCATE/DDL.
-- - application role has no permission to disable triggers.
-- - separate security approval controls the one-way policy update.
-- A DB owner/superuser can bypass triggers, so this is not tamper-proof.
