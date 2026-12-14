package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.DriverManager;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Production profile uses app-only JDBC secrets. A separate migration
 * principal runs Flyway BEFORE the Spring application is started.
 */
@Testcontainers
@ActiveProfiles("production")
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false"
})
class ProductionMigrationBoundaryIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES =
        new PostgreSQLContainer("postgres:16-alpine");

    private static final String MIGRATOR = "pos_prod_migrator";
    private static final String MIGRATION_PASSWORD = "test-migration-password";
    private static final String RUNTIME = "pos_prod_runtime";
    private static final String RUNTIME_PASSWORD = "test-runtime-password";
    private static boolean initialized;

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        initializeDatabase();
        registry.add("DB_URL", POSTGRES::getJdbcUrl);
        registry.add("DB_APP_USER", () -> RUNTIME);
        registry.add("DB_APP_PASSWORD", () -> RUNTIME_PASSWORD);
    }

    private static synchronized void initializeDatabase() {
        if (initialized) return;
        if (!POSTGRES.isRunning()) POSTGRES.start();

        // Bootstrap uses only Testcontainers admin; not a deployment script.
        try (var admin = DriverManager.getConnection(POSTGRES.getJdbcUrl(),
                POSTGRES.getUsername(), POSTGRES.getPassword());
             var sql = admin.createStatement()) {
            sql.execute("CREATE ROLE " + MIGRATOR
                + " LOGIN PASSWORD '" + MIGRATION_PASSWORD + "'");
            sql.execute("CREATE ROLE " + RUNTIME
                + " LOGIN PASSWORD '" + RUNTIME_PASSWORD + "'");
            sql.execute("ALTER SCHEMA public OWNER TO " + MIGRATOR);
            sql.execute("GRANT USAGE ON SCHEMA public TO " + RUNTIME);
        } catch (Exception exception) {
            throw new IllegalStateException("Isolated production test role bootstrap failed", exception);
        }

        // The migrations run on an independent connection as a separate
        // non-superuser principal. The application has no Flyway credentials.
        Flyway.configure()
            .dataSource(POSTGRES.getJdbcUrl(), MIGRATOR, MIGRATION_PASSWORD)
            .locations("classpath:db/migration")
            .load().migrate();

        JdbcTemplate adminJdbc = new JdbcTemplate(new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        adminJdbc.execute("GRANT SELECT ON ALL TABLES IN SCHEMA public TO " + RUNTIME);
        initialized = true;
    }

    @Autowired DataSource dataSource;
    @Autowired ApplicationContext context;
    @Autowired Environment environment;
    @Autowired JdbcTemplate jdbc;
    @Autowired ProviderEvidenceDbRolePreflight evidenceGuard;

    @Test
    void productionUsesOnlyNonownerApplicationConnection() throws Exception {
        try (var connection = dataSource.getConnection()) {
            assertEquals(RUNTIME, connection.getMetaData().getUserName());
            assertTrue(connection.isValid(2));
        }
        assertEquals(RUNTIME, jdbc.queryForObject("SELECT current_user", String.class));
        assertEquals(Boolean.FALSE,
            environment.getProperty("spring.flyway.enabled", Boolean.class));
        assertTrue(context.getBeansOfType(Flyway.class).isEmpty(),
            "Flyway must not be started inside production application JVM");
        assertEquals(Boolean.TRUE, environment.getProperty(
            "fac.pos.security.evidence-db-role-preflight-enabled", Boolean.class));
        assertDoesNotThrow(evidenceGuard::verify);
        assertEquals(Boolean.FALSE,environment.getProperty("fac.pos.sales.reconciliation-request-enabled",Boolean.class));
    }

    @Test
    void productionProfileStartsOnlyAgainstAlreadyMigratedSchema() {
        // V35 review decisions, V36 catalog, V37 unapproved price DRAFTs
        // and V38 unapproved review proposals. Only migrator applies schema.
        // The separate migrator applies all versions, never app credentials.
        // V56 adds dormant, unverified candidate stock balance/receipt
        // tables. This is schema existence, NOT runtime write authority.
        assertEquals(63, jdbc.queryForObject("""
            SELECT max(version::integer) FROM flyway_schema_history
            WHERE success = true
            """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = 'pos_internal_catalog_products'
            """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = 'pos_internal_unit_definition_proposals'
            """, Integer.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.catalog.internal-unit-proposal-enabled", Boolean.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = 'pos_internal_unit_conversion_candidates'
            """, Integer.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.catalog.internal-unit-conversion-proposal-enabled", Boolean.class));
        assertTrue(context.getBeansOfType(
            com.fac.pos.catalog.service.InternalUnitConversionCandidateService.class).isEmpty());
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_unit_conversion_candidates', 'INSERT')",
            Boolean.class));
        // V62 is an additive exact-scope draft history index, not an API grant.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_index i
            JOIN pg_class c ON c.oid=i.indexrelid
            WHERE i.indrelid='pos_identity_drafts'::regclass
              AND c.relname='idx_pos_identity_drafts_owner_terminal_history'
              AND i.indisvalid AND i.indisready AND NOT i.indisunique
            """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_indexes
            WHERE schemaname=current_schema() AND tablename='pos_identity_drafts'
              AND indexname='idx_pos_identity_drafts_actor_scope'
            """, Integer.class));
        // V47 is proposal history, not current stock or production authority.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = 'pos_internal_stock_count_proposals'
            """, Integer.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.inventory.stock-count-proposal-enabled", Boolean.class));
        assertTrue(context.getBeansOfType(
            com.fac.pos.inventory.service.InternalStockCountProposalService.class).isEmpty());
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_stock_count_proposals', 'INSERT')",
            Boolean.class));
        // V63 only adds a historical read index; the existing V47 index stays.
        for (String index : java.util.List.of("idx_internal_stock_count_store_history",
                "idx_internal_stock_count_dimension_history")) {
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pg_index i
                JOIN pg_class c ON c.oid=i.indexrelid
                WHERE i.indrelid='pos_internal_stock_count_proposals'::regclass
                  AND c.relname=? AND i.indisvalid AND i.indisready AND NOT i.indisunique
                """, Integer.class, index));
        }
        assertTrue(context.getBeansOfType(
            com.fac.pos.inventory.controller.InternalStockCountProposalReadController.class).isEmpty());
        for (String privilege : java.util.List.of("UPDATE", "DELETE")) {
            assertEquals(Boolean.FALSE, jdbc.queryForObject(
                "SELECT has_table_privilege('pos_internal_stock_count_proposals', ?)",
                Boolean.class, privilege));
        }
        // V54 stock candidate rows are mathematical evidence, never sellable stock.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema=current_schema()
              AND table_name='pos_internal_stock_candidate_events'
            """, Integer.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_stock_candidate_events', 'INSERT')",
            Boolean.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_stock_candidate_events', 'UPDATE')",
            Boolean.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_stock_candidate_events', 'DELETE')",
            Boolean.class));
        assertEquals(3, jdbc.queryForObject("""
            SELECT count(*) FROM pg_trigger
            WHERE tgrelid='pos_internal_stock_candidate_events'::regclass
              AND NOT tgisinternal
            """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_indexes
            WHERE tablename='pos_internal_stock_candidate_events'
              AND indexname='idx_stock_candidate_scoped_history'
            """, Integer.class));
        // V55 protects candidate-only evidence version continuity.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_trigger
            WHERE tgrelid='pos_internal_stock_candidate_events'::regclass
              AND tgname='trg_stock_candidate_version_insert'
              AND NOT tgisinternal
            """, Integer.class));

        // V56 holds are test-only. App role may inspect metadata under
        // production bootstrap, but MUST NOT be allowed to write candidate
        // balances or receipts, nor have an active Spring admission bean.
        assertTrue(context.getBeansOfType(
            com.fac.pos.inventory.model.InternalStockHoldCandidateAdmission.class).isEmpty());
        for (String table : java.util.List.of(
                "pos_internal_stock_hold_candidate_balances",
                "pos_internal_stock_hold_candidate_receipts")) {
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema=current_schema() AND table_name=?
                """, Integer.class, table));
            for (String privilege : java.util.List.of("INSERT", "UPDATE", "DELETE")) {
                assertEquals(Boolean.FALSE, jdbc.queryForObject(
                    "SELECT has_table_privilege(?, ?)",
                    Boolean.class, table, privilege));
            }
        }

        // V57 is candidate per-hold settlement evidence, never live stock.
        assertTrue(context.getBeansOfType(
            com.fac.pos.inventory.model.InternalStockHoldCandidateSettlement.class).isEmpty());
        for (String table : java.util.List.of(
                "pos_internal_stock_hold_candidate_states",
                "pos_internal_stock_hold_candidate_settlements")) {
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema=current_schema() AND table_name=?
                """, Integer.class, table));
            for (String privilege : java.util.List.of("INSERT", "UPDATE", "DELETE")) {
                assertEquals(Boolean.FALSE, jdbc.queryForObject(
                    "SELECT has_table_privilege(?, ?)",
                    Boolean.class, table, privilege));
            }
        }
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_trigger
            WHERE tgrelid='pos_internal_stock_hold_candidate_receipts'::regclass
              AND tgname='trg_stock_candidate_hold_open'
              AND NOT tgisinternal
            """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_trigger
            WHERE tgrelid='pos_internal_stock_hold_candidate_settlements'::regclass
              AND tgname='trg_stock_candidate_settlement_finality'
              AND NOT tgisinternal
            """, Integer.class));

        // V58 is a source-only, all-or-nothing basket stock proof. Runtime
        // must neither register its JDBC helper nor WRITE either new table.
        assertTrue(context.getBeansOfType(
            com.fac.pos.inventory.model.InternalStockHoldCandidateBasketAdmission.class)
            .isEmpty());
        for (String table : java.util.List.of(
                "pos_internal_stock_hold_candidate_batches",
                "pos_internal_stock_hold_candidate_batch_lines")) {
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema=current_schema() AND table_name=?
                """, Integer.class, table));
            for (String privilege : java.util.List.of("INSERT", "UPDATE", "DELETE")) {
                assertEquals(Boolean.FALSE, jdbc.queryForObject(
                    "SELECT has_table_privilege(?, ?)",
                    Boolean.class, table, privilege));
            }
        }
        for (String tableAndTrigger : java.util.List.of(
                "pos_internal_stock_hold_candidate_batches|trg_stock_batch_finality",
                "pos_internal_stock_hold_candidate_batch_lines|trg_stock_batch_line_finality")) {
            String[] parts = tableAndTrigger.split("\\|");
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pg_trigger
                WHERE tgrelid = ?::regclass AND tgname=?
                  AND NOT tgisinternal
                """, Integer.class, parts[0], parts[1]));
        }

        // V59/V60 are dormant candidate-only whole-basket settlement proofs.
        // Production must not register a release bean or grant any DML.
        assertTrue(context.getBeansOfType(
            com.fac.pos.inventory.model.InternalStockHoldCandidateBasketRelease.class)
            .isEmpty());
        assertTrue(context.getBeansOfType(
            com.fac.pos.inventory.model.InternalStockHoldCandidateBasketSettlement.class)
            .isEmpty());
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.columns
            WHERE table_schema=current_schema()
              AND table_name='pos_internal_stock_hold_candidate_batch_releases'
              AND column_name='action' AND is_nullable='NO'
            """, Integer.class));
        for (String table : java.util.List.of(
                "pos_internal_stock_hold_candidate_batch_releases",
                "pos_internal_stock_hold_candidate_batch_release_lines")) {
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema=current_schema() AND table_name=?
                """, Integer.class, table));
            for (String privilege : java.util.List.of("INSERT", "UPDATE", "DELETE")) {
                assertEquals(Boolean.FALSE, jdbc.queryForObject(
                    "SELECT has_table_privilege(?, ?)",
                    Boolean.class, table, privilege));
            }
        }
        for (String name : java.util.List.of(
                "trg_candidate_batch_release_finality",
                "trg_candidate_batch_release_line_guard")) {
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pg_trigger
                WHERE tgname=? AND NOT tgisinternal
                """, Integer.class, name));
        }

        // V48 is category proposal history only; production remains fail-closed.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = 'pos_internal_category_proposals'
            """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = 'pos_internal_product_category_proposals'
            """, Integer.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.catalog.internal-category-proposal-enabled", Boolean.class));
        assertTrue(context.getBeansOfType(
            com.fac.pos.catalog.service.InternalProductCategoryProposalService.class).isEmpty());
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_category_proposals', 'INSERT')",
            Boolean.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_product_category_proposals', 'INSERT')",
            Boolean.class));
        // V53 records independent owner review recommendations only.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema=current_schema()
              AND table_name='pos_internal_category_review_events'
            """, Integer.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.catalog.internal-category-review-enabled", Boolean.class));
        assertTrue(context.getBeansOfType(
            com.fac.pos.catalog.service.InternalCategoryOwnerReviewService.class).isEmpty());
        assertTrue(context.getBeansOfType(
            com.fac.pos.catalog.controller.InternalCategoryOwnerReviewController.class).isEmpty());
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_category_review_events', 'INSERT')",
            Boolean.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_category_review_events', 'UPDATE')",
            Boolean.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_category_review_events', 'DELETE')",
            Boolean.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_indexes
            WHERE schemaname=current_schema()
              AND tablename='pos_internal_category_review_events'
              AND indexname='idx_internal_category_review_history'
            """, Integer.class));
        assertEquals(3, jdbc.queryForObject("""
            SELECT count(*) FROM pg_trigger
            WHERE tgrelid='pos_internal_category_review_events'::regclass
              AND NOT tgisinternal
            """, Integer.class));

        // V61 remains dormant; runtime must have no cash-detail mutation privilege.
        for (String privilege : java.util.List.of("INSERT","UPDATE","DELETE","TRUNCATE")) {
            assertEquals(Boolean.FALSE,jdbc.queryForObject(
                "SELECT has_table_privilege('pos_sale_cash_confirmation_details', ?)",
                Boolean.class,privilege));
        }
        // V49 candidates are never admitted to production policy routing.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = 'pos_source_policy_proposals'
            """, Integer.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_source_policy_proposals', 'INSERT')",
            Boolean.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_source_policy_proposals', 'UPDATE')",
            Boolean.class));
        // V50 review claims are immutable, unverified and never active sources.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema=current_schema()
              AND table_name='pos_source_policy_review_revisions'
            """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema=current_schema()
              AND table_name='pos_source_policy_review_claims'
            """, Integer.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_source_policy_review_revisions', 'INSERT')",
            Boolean.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_source_policy_review_revisions', 'UPDATE')",
            Boolean.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_source_policy_review_claims', 'INSERT')",
            Boolean.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_source_policy_review_claims', 'UPDATE')",
            Boolean.class));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pg_trigger
            WHERE tgrelid='pos_source_policy_review_claims'::regclass
              AND NOT tgisinternal
              AND tgname IN ('trg_source_policy_review_claim_insert_guard',
                             'trg_source_policy_review_claim_immutable')
            """, Integer.class));
        // V51 EXTERNAL evidence digest metadata never admits provider readiness.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema=current_schema()
              AND table_name='pos_external_provider_evidence_submissions'
            """, Integer.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_external_provider_evidence_submissions', 'INSERT')",
            Boolean.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_external_provider_evidence_submissions', 'UPDATE')",
            Boolean.class));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pg_trigger
            WHERE tgrelid='pos_external_provider_evidence_submissions'::regclass
              AND NOT tgisinternal
              AND tgname IN ('trg_external_evidence_insert_guard',
                             'trg_external_evidence_immutable')
            """, Integer.class));
        // V46 closes direct-SQL non-reduced-ratio insertion; existing rows validated.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_constraint
            WHERE conname='ck_unit_conversion_reduced'
              AND contype='c' AND convalidated
              AND pg_get_constraintdef(oid) LIKE '%gcd(%'
            """, Integer.class));
        assertTrue(context.getBeansOfType(
            com.fac.pos.catalog.service.InternalUnitDefinitionProposalService.class).isEmpty());
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_unit_definition_proposals', 'INSERT')",
            Boolean.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = 'pos_internal_price_drafts'
            """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = 'pos_internal_price_review_proposals'
            """, Integer.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.pricing.internal-review-proposal-enabled", Boolean.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.pricing.internal-review-readiness-enabled", Boolean.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.pricing.internal-policy-evidence-enabled", Boolean.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.pricing.internal-policy-integrity-enabled", Boolean.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.pricing.internal-evidence-vault-enabled", Boolean.class));
        assertTrue(context.getBeansOfType(
            com.fac.pos.pricing.service.InternalEvidenceVaultService.class).isEmpty());
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = 'pos_internal_price_policy_evidence_vault'
            """, Integer.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_price_policy_evidence_vault', 'INSERT')",
            Boolean.class));
        // V42 must validate all historical V39 -> V40/V41 identity links,
        // not add NOT VALID or silently repair mismatched evidence metadata.
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_constraint
            WHERE conname='fk_price_integrity_v42_exact_claim'
              AND contype='f' AND convalidated
            """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_constraint
            WHERE conname='fk_price_vault_v42_exact_claim'
              AND contype='f' AND convalidated
            """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_constraint
            WHERE conname='fk_price_evidence_v43_exact_proposal_version'
              AND contype='f' AND convalidated
            """, Integer.class));
        assertTrue(context.getBeansOfType(
            com.fac.pos.pricing.service.InternalPricePolicyIntegrityService.class).isEmpty());
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = 'pos_internal_price_policy_integrity_findings'
            """, Integer.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_price_policy_integrity_findings', 'INSERT')",
            Boolean.class));
        assertTrue(context.getBeansOfType(
            com.fac.pos.pricing.service.InternalPricePolicyEvidenceService.class).isEmpty());
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = 'pos_internal_price_policy_evidence_submissions'
            """, Integer.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_price_policy_evidence_submissions', 'INSERT')",
            Boolean.class));
        assertTrue(context.getBeansOfType(
            com.fac.pos.pricing.controller.InternalPriceReviewReadinessController.class).isEmpty());
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_price_review_proposals', 'INSERT')",
            Boolean.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.pricing.internal-draft-enabled", Boolean.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
            "SELECT has_table_privilege('pos_internal_price_drafts', 'INSERT')",
            Boolean.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_indexes
            WHERE schemaname = current_schema()
              AND tablename = 'pos_internal_product_category_proposals'
              AND indexname = 'idx_internal_category_product_history'
            """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_indexes
            WHERE schemaname = current_schema()
              AND tablename = 'pos_audit_events'
              AND indexname = 'idx_pos_audit_merchant_created_id'
            """, Integer.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.sales.provider-reference-vault-enabled", Boolean.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.sales.reservation-enabled", Boolean.class));
        assertEquals(Boolean.FALSE, environment.getProperty(
            "fac.pos.sales.provider-v2-integrity-audit-enabled", Boolean.class));
    }

    @Test
    void restrictedProductionUserCannotMutateImmutableEvidence() {
        assertThrows(org.springframework.dao.DataAccessException.class, () ->
            jdbc.execute("TRUNCATE TABLE pos_provider_v2_integrity_audit_events"));
        assertThrows(org.springframework.dao.DataAccessException.class, () ->
            jdbc.execute("TRUNCATE TABLE pos_reconciliation_review_evidence"));
        assertThrows(org.springframework.dao.DataAccessException.class, () ->
            jdbc.execute("TRUNCATE TABLE pos_reconciliation_review_requests"));
        assertThrows(org.springframework.dao.DataAccessException.class, () ->
            jdbc.execute("TRUNCATE TABLE pos_reconciliation_review_decisions"));
        assertThrows(org.springframework.dao.DataAccessException.class, () ->
            jdbc.execute("DELETE FROM pos_provider_reference_write_policy"));
        for(String relation:java.util.List.of("pos_reconciliation_review_evidence",
                "pos_reconciliation_review_requests","pos_reconciliation_review_decisions")){
            assertEquals(Boolean.FALSE,jdbc.queryForObject(
                "SELECT has_table_privilege(?, 'INSERT') OR has_any_column_privilege(?, 'INSERT')",
                Boolean.class,relation,relation));
        }
        assertDoesNotThrow(evidenceGuard::verify);
    }
}
