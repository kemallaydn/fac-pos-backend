package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Exercises PostgreSQL effective privileges with a real non-owner login,
 * not a mock role. Does not touch any live/connected database.
 */
@Testcontainers
class ProviderEvidenceDbRolePreflightIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static final String RESTRICTED_ROLE = "pos_evidence_restricted";

    @Test
    void separateMigrationOwnerFromRuntimeAndRejectInheritedWriteGrants() throws Exception {
        Flyway.configure()
            .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
            .locations("classpath:db/migration")
            .load().migrate();

        JdbcTemplate ownerJdbc = new JdbcTemplate(new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        assertThrows(IllegalStateException.class,
            () -> new ProviderEvidenceDbRolePreflight(ownerJdbc, true).verify(),
            "Flyway owner must not be used as the runtime role");

        try (var admin = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = admin.createStatement()) {
            statement.execute("CREATE ROLE " + RESTRICTED_ROLE +
                " LOGIN PASSWORD 'integration-restricted-password'");
            statement.execute("GRANT USAGE ON SCHEMA public TO " + RESTRICTED_ROLE);
            statement.execute("""
                GRANT SELECT ON TABLE
                    pos_sale_provider_reference_bindings,
                    pos_sale_provider_reference_vault,
                    pos_sale_provider_reference_vault_versions,
                    pos_provider_reference_write_policy,
                    pos_provider_v2_integrity_audit_events,
                    pos_reconciliation_review_evidence,
                    pos_reconciliation_review_requests,
                    pos_reconciliation_review_decisions
                TO %s
                """.formatted(RESTRICTED_ROLE));
            statement.execute("""
                GRANT INSERT ON TABLE
                    pos_sale_provider_reference_bindings,
                    pos_sale_provider_reference_vault,
                    pos_sale_provider_reference_vault_versions,
                    pos_provider_v2_integrity_audit_events
                TO %s
                """.formatted(RESTRICTED_ROLE));
        }

        JdbcTemplate restrictedJdbc = new JdbcTemplate(new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), RESTRICTED_ROLE, "integration-restricted-password"));
        var guard = new ProviderEvidenceDbRolePreflight(restrictedJdbc, true);
        assertDoesNotThrow(guard::verify, "Non-owner SELECT/INSERT-only role should pass");

        ownerJdbc.execute("GRANT UPDATE ON pos_sale_provider_reference_vault TO " + RESTRICTED_ROLE);
        assertThrows(IllegalStateException.class, guard::verify,
            "Even one UPDATE grant on immutable evidence must block startup");
        ownerJdbc.execute("REVOKE UPDATE ON pos_sale_provider_reference_vault FROM " + RESTRICTED_ROLE);
        assertDoesNotThrow(guard::verify);

        ownerJdbc.execute("GRANT CREATE ON SCHEMA public TO " + RESTRICTED_ROLE);
        assertThrows(IllegalStateException.class, guard::verify,
            "Runtime schema DDL permission must block startup");
        ownerJdbc.execute("REVOKE CREATE ON SCHEMA public FROM " + RESTRICTED_ROLE);
        assertDoesNotThrow(guard::verify);

        ownerJdbc.execute("GRANT TRUNCATE ON pos_provider_v2_integrity_audit_events TO " + RESTRICTED_ROLE);
        assertThrows(IllegalStateException.class, guard::verify,
            "Immutable evidence could be destroyed by TRUNCATE without a trigger");

        ownerJdbc.execute("REVOKE TRUNCATE ON pos_provider_v2_integrity_audit_events FROM " + RESTRICTED_ROLE);
        assertDoesNotThrow(guard::verify);
        for(String relation:java.util.List.of("pos_reconciliation_review_evidence",
                "pos_reconciliation_review_requests","pos_reconciliation_review_decisions")){
            ownerJdbc.execute("GRANT UPDATE ON "+relation+" TO "+RESTRICTED_ROLE);
            assertThrows(IllegalStateException.class,guard::verify);
            ownerJdbc.execute("REVOKE UPDATE ON "+relation+" FROM "+RESTRICTED_ROLE);
            assertDoesNotThrow(guard::verify);
            ownerJdbc.execute("GRANT INSERT ON "+relation+" TO "+RESTRICTED_ROLE);
            assertThrows(IllegalStateException.class,guard::verify);
            ownerJdbc.execute("REVOKE INSERT ON "+relation+" FROM "+RESTRICTED_ROLE);
            assertDoesNotThrow(guard::verify);
            String column=relation.endsWith("_decisions")?"request_id":"id";
            for(String privilege:java.util.List.of("INSERT","UPDATE")){
                ownerJdbc.execute("GRANT "+privilege+" ("+column+") ON "+relation+" TO "+RESTRICTED_ROLE);
                assertThrows(IllegalStateException.class,guard::verify,"Column grants must not bypass startup guard");
                ownerJdbc.execute("REVOKE "+privilege+" ("+column+") ON "+relation+" FROM "+RESTRICTED_ROLE);
                assertDoesNotThrow(guard::verify);
            }
        }
        ownerJdbc.execute("CREATE ROLE pos_evidence_group_owner NOLOGIN");
        ownerJdbc.execute("ALTER TABLE pos_provider_v2_integrity_audit_events OWNER TO pos_evidence_group_owner");
        ownerJdbc.execute("GRANT pos_evidence_group_owner TO " + RESTRICTED_ROLE +
            " WITH INHERIT FALSE, SET TRUE");
        assertThrows(IllegalStateException.class, guard::verify,
            "NOINHERIT membership still allows SET ROLE into evidence table owner");
    }
}
