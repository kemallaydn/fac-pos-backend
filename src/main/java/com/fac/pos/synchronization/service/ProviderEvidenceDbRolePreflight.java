package com.fac.pos.synchronization.service;

import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Opt-in startup guard for the ACTUAL configured application JDBC user.
 *
 * This checks effective PostgreSQL privileges, not only the username.
 * Flyway must use an independently provisioned migration account when
 * enabled. No DDL, GRANT, REVOKE, or financial operation is performed.
 */
@Component
public final class ProviderEvidenceDbRolePreflight implements ApplicationRunner {
    private static final int EXPECTED_TABLES = 8;
    private final JdbcTemplate jdbc;
    private final boolean enabled;

    @Autowired
    public ProviderEvidenceDbRolePreflight(JdbcTemplate jdbc,
            @Value("${fac.pos.security.evidence-db-role-preflight-enabled:false}") boolean enabled) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.enabled = enabled;
    }

    @Override
    public void run(ApplicationArguments args) {
        verify();
    }

    void verify() {
        if (!enabled) return;

        // pg_roles is publicly readable but masks secrets; never log role
        // names or connection strings in failed safety checks.
        Boolean privilegedRole = jdbc.queryForObject("""
            SELECT current_user <> session_user
                OR coalesce(bool_or(rolsuper OR rolcreaterole
                                    OR rolbypassrls OR rolreplication), true)
              FROM pg_roles
             WHERE rolname IN (current_user, session_user)
            """, Boolean.class);
        if (privilegedRole == null || privilegedRole) throw unsafe();

        Boolean canCreateSchemaObjects = jdbc.queryForObject("""
            SELECT has_schema_privilege('public', 'CREATE')
                OR has_database_privilege(current_database(), 'CREATE')
            """, Boolean.class);
        if (canCreateSchemaObjects == null || canCreateSchemaObjects) throw unsafe();

        List<EvidencePrivilege> privileges = jdbc.query("""
            SELECT c.relname,
                   (pg_has_role(c.relowner, 'MEMBER')
                     OR pg_has_role(c.relowner, 'USAGE')) AS inherits_owner,
                   (has_table_privilege(c.oid, 'UPDATE') OR has_any_column_privilege(c.oid, 'UPDATE')) AS can_update,
                   has_table_privilege(c.oid, 'DELETE') AS can_delete,
                   has_table_privilege(c.oid, 'TRUNCATE') AS can_truncate,
                   (c.relname IN ('pos_reconciliation_review_evidence',
                     'pos_reconciliation_review_requests','pos_reconciliation_review_decisions')
                     AND (has_table_privilege(c.oid, 'INSERT') OR has_any_column_privilege(c.oid, 'INSERT')))
                     AS can_insert_dormant
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'public' AND c.relkind IN ('r', 'p')
               AND c.relname IN (
                 'pos_sale_provider_reference_bindings',
                 'pos_sale_provider_reference_vault',
                 'pos_sale_provider_reference_vault_versions',
                 'pos_provider_reference_write_policy',
                 'pos_provider_v2_integrity_audit_events',
                 'pos_reconciliation_review_evidence',
                 'pos_reconciliation_review_requests',
                 'pos_reconciliation_review_decisions'
               )
            """, (rs, row) -> new EvidencePrivilege(
                rs.getString("relname"),
                rs.getBoolean("inherits_owner"),
                rs.getBoolean("can_update"),
                rs.getBoolean("can_delete"),
                rs.getBoolean("can_truncate"),
                rs.getBoolean("can_insert_dormant")));

        if (privileges.size() != EXPECTED_TABLES
                || privileges.stream().anyMatch(EvidencePrivilege::unsafe)) {
            throw unsafe();
        }

        // Guarded deployment cannot insert dormant reconciliation evidence, requests or decisions.
        // This is only a startup snapshot for the current connection role.
        // Privileges may change later, and a DBA/superuser can bypass triggers.
        // Production additionally requires DB-managed grants and monitoring.
    }

    private static IllegalStateException unsafe() {
        return new IllegalStateException(
            "Provider evidence database role lacks required least-privilege isolation");
    }

    private record EvidencePrivilege(String relation, boolean inheritsOwner,
                                     boolean canUpdate, boolean canDelete,
                                     boolean canTruncate, boolean canInsertDormant) {
        boolean unsafe() {
            return inheritsOwner || canUpdate || canDelete || canTruncate || canInsertDormant;
        }
    }
}
