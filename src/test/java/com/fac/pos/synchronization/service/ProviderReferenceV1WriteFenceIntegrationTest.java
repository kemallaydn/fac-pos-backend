package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import com.fac.pos.synchronization.port.ProviderReferenceAuditAuthority;
import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository;
import com.fac.pos.synchronization.repository.SaleProviderReferenceBindingRepository;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Isolated PostgreSQL 16 instance validates Flyway V13 global write fence. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.sales.provider-reference-vault-enabled=true"
})
class ProviderReferenceV1WriteFenceIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("fac.pos.sales.provider-reference-vault-key-v1", () ->
            Base64.getEncoder().encodeToString(
                "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8)));
        registry.add("fac.pos.sales.provider-reference-vault-key-v2", () ->
            Base64.getEncoder().encodeToString(
                "fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8)));
        registry.add("fac.pos.sales.provider-v2-integrity-audit-hmac-key", () ->
            Base64.getEncoder().encodeToString(
                "a1b2c3d4e5f67890a1b2c3d4e5f67890".getBytes(StandardCharsets.UTF_8)));
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired SaleIdempotencyKeyRepository saleKeys;
    @Autowired SaleProviderReferenceBindingRepository bindingRepository;
    @Autowired ProviderReferenceVaultRepository repository;
    @Autowired ProviderReferenceVault v1Writer;
    @Autowired ProviderReferenceCipher v1Cipher;
    @Autowired ProviderReferenceCipherV2 v2Cipher;
    @Autowired ProviderReferenceAuditAuthority defaultSecurityAuditAuthority;
    @Autowired ProviderReferenceV2IntegrityAuditService configuredIntegrityAudit;
    @Autowired ProviderReferenceV2AuditTrail auditTrail;
    @Autowired PlatformTransactionManager txManager;

    private record Scope(SaleProviderReferenceBinding binding, UUID merchant,
                         UUID store, UUID terminal, UUID actor) {}

    private Scope seed() {
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
        UUID terminal = UUID.randomUUID(), actor = UUID.randomUUID();
        UUID sale = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-16T09:00:00Z");
        Timestamp t = Timestamp.from(now);
        String unique = merchant.toString().substring(0, 12);
        jdbc.update("INSERT INTO pos_merchants (id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,?,'ACTIVE',?,?)", merchant, "FENCE-" + unique, "Merchant", t, t);
        jdbc.update("INSERT INTO pos_stores (id,merchant_id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,'ST','Store','ACTIVE',?,?)", store, merchant, t, t);
        jdbc.update("INSERT INTO pos_terminals (id,merchant_id,store_id,code,status,created_at,updated_at) " +
            "VALUES (?,?,?,'T','PENDING',?,?)", terminal, merchant, store, t, t);
        jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) " +
            "VALUES (?,?,'Tester',true,?,?)", actor, "fence-" + unique, t, t);
        assertEquals(1, saleKeys.insertIfAbsent(sale, merchant, store,
            terminal, UUID.randomUUID(), "a".repeat(64), actor, now));
        assertEquals(1, bindingRepository.insertIfAbsent(UUID.randomUUID(), merchant,
            store, terminal, sale, "TMS", "TRUSTED_TEST_ISSUER", "b".repeat(64),
            "c".repeat(64), now.minusSeconds(30), actor, now));
        var binding = bindingRepository.findByMerchantIdAndSaleKeyIdAndProviderKind(
            merchant, sale, Kind.TMS).orElseThrow();
        return new Scope(binding, merchant, store, terminal, actor);
    }

    private ProviderReferenceVault v2Writer() {
        return new ProviderReferenceVault(v1Cipher, v2Cipher,
            repository, true, 2, Clock.systemUTC());
    }

    private int closeFence() {
        return jdbc.update("""
            UPDATE pos_provider_reference_write_policy
               SET v1_writes_allowed = false,
                   change_ticket = 'SECURITY_APPROVED_V2_CUTOVER',
                   changed_at = now()
             WHERE singleton_id = 1
            """);
    }

    @Test
    void actualSpringDefaultSecurityAuthorityAndFeatureGateRejectGlobalAudit() {
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            () -> defaultSecurityAuditAuthority.requireSecurityAuditor("merchant-owner"));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            () -> configuredIntegrityAudit.inspectPage("merchant-owner", null, 10));
    }

    @Test
    @Transactional
    void authorizedV2AuditPaginatesAllMerchantsWithoutExposingReference() {
        Scope first = seed();
        Scope second = seed();
        assertTrue(v2Writer().storeIfEnabled(first.binding, "VENDOR-PROVIDER-REF-ONE", first.actor));
        assertTrue(v2Writer().storeIfEnabled(second.binding, "VENDOR-PROVIDER-REF-TWO", second.actor));

        ProviderReferenceAuditAuthority securityOfficer =
            org.mockito.Mockito.mock(ProviderReferenceAuditAuthority.class);
        var auditor = new ProviderReferenceV2IntegrityAuditService(
            securityOfficer, repository, bindingRepository, v2Cipher, auditTrail, true);

        var firstPage = auditor.inspectPage("verified-security-officer", null, 1);
        assertEquals(1, firstPage.examined());
        assertTrue(firstPage.hasMore());
        assertNotNull(firstPage.nextAfterBindingId());
        assertFalse(firstPage.v1KeyRetirementAuthorized());

        var secondPage = auditor.inspectPage(
            "verified-security-officer", firstPage.nextAfterBindingId(), 1);
        assertEquals(1, secondPage.examined());
        assertFalse(secondPage.hasMore());
        assertNotEquals(firstPage.nextAfterBindingId(), secondPage.nextAfterBindingId());
        assertFalse(secondPage.v1KeyRetirementAuthorized());
        assertFalse(firstPage.toString().contains("VENDOR-PROVIDER"));
        assertFalse(secondPage.toString().contains("VENDOR-PROVIDER"));

        org.mockito.Mockito.verify(securityOfficer, org.mockito.Mockito.times(2))
            .requireSecurityAuditor("verified-security-officer");
    }

    @Test
    @Transactional
    void wrongServerV2KeyCausesGlobalCryptographicAuditFailure() {
        Scope scope = seed();
        assertTrue(v2Writer().storeIfEnabled(scope.binding, "CANNOT-DECRYPT-WITH-WRONG-KEY", scope.actor));
        var otherKey = new ProviderReferenceCipherV2(
            Base64.getEncoder().encodeToString(
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa".getBytes(StandardCharsets.UTF_8)));
        ProviderReferenceAuditAuthority securityOfficer =
            org.mockito.Mockito.mock(ProviderReferenceAuditAuthority.class);
        var auditor = new ProviderReferenceV2IntegrityAuditService(
            securityOfficer, repository, bindingRepository, otherKey, auditTrail, true);
        var error = assertThrows(IllegalStateException.class,
            () -> auditor.inspectPage("verified-security-officer", null, 10));
        assertEquals("Provider V2 integrity verification failed", error.getMessage());
        assertFalse(error.getMessage().contains("CANNOT-DECRYPT"));
    }

    @Test
    void v14JournalUsesHmacAndRejectsUpdateDeleteAtSqlLevel() {
        UUID scan = UUID.randomUUID();
        String caller = "security-officer-internal-identity-98765";
        assertTrue(auditTrail.available());
        auditTrail.record(scan, caller, UUID.randomUUID(),
            ProviderReferenceV2AuditTrail.Outcome.STARTED, 5, 0);
        auditTrail.record(scan, caller, null,
            ProviderReferenceV2AuditTrail.Outcome.SUCCEEDED, 5, 3);

        var events = jdbc.queryForList("""
            SELECT actor_hmac_sha256, identity_verified, outcome, page_size, examined
            FROM pos_provider_v2_integrity_audit_events WHERE scan_id = ?
            ORDER BY created_at, outcome
            """, scan);
        assertEquals(2, events.size());
        String first = (String) events.get(0).get("actor_hmac_sha256");
        String second = (String) events.get(1).get("actor_hmac_sha256");
        assertEquals(first, second);
        assertTrue(first.matches("[0-9a-f]{64}"));
        assertNotEquals(caller, first);
        assertTrue(events.stream().allMatch(e -> Boolean.TRUE.equals(e.get("identity_verified"))));
        assertTrue(events.stream().anyMatch(e -> "STARTED".equals(e.get("outcome"))));
        assertTrue(events.stream().anyMatch(e -> "SUCCEEDED".equals(e.get("outcome"))));
        // V14 unique partial index also prevents mutually contradictory
        // terminal audit states from separate threads/processes.
        assertThrows(DataAccessException.class, () ->
            auditTrail.record(scan, caller, null,
                ProviderReferenceV2AuditTrail.Outcome.FAILED, 5, 0));
        assertThrows(DataAccessException.class, () ->
            auditTrail.record(scan, caller, null,
                ProviderReferenceV2AuditTrail.Outcome.DENIED, 5, 0));
        assertThrows(DataAccessException.class, () -> jdbc.update(
            "UPDATE pos_provider_v2_integrity_audit_events SET examined = 0 WHERE scan_id = ?", scan));
        assertThrows(DataAccessException.class, () -> jdbc.update(
            "DELETE FROM pos_provider_v2_integrity_audit_events WHERE scan_id = ?", scan));
        assertEquals(2L, jdbc.queryForObject(
            "SELECT count(*) FROM pos_provider_v2_integrity_audit_events WHERE scan_id = ?",
            Long.class, scan));
    }

    @Test
    void v14AuditEventsSurviveUnrelatedPageTransactionRollback() {
        UUID scan = UUID.randomUUID();
        TransactionTemplate tx = new TransactionTemplate(txManager);
        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(ignored -> {
            auditTrail.record(scan, "verified-security-identity", null,
                ProviderReferenceV2AuditTrail.Outcome.STARTED, 1, 0);
            throw new IllegalStateException("simulate outer page rollback");
        }));
        assertEquals(1L, jdbc.queryForObject(
            "SELECT count(*) FROM pos_provider_v2_integrity_audit_events WHERE scan_id = ?",
            Long.class, scan));
    }

    @Test
    void v14DeniedEventNeverClaimsVerifiedIdentity() {
        UUID scan = UUID.randomUUID();
        auditTrail.record(scan, "unverified-request-claim", null,
            ProviderReferenceV2AuditTrail.Outcome.DENIED, 9, 0);
        Boolean verified = jdbc.queryForObject(
            "SELECT identity_verified FROM pos_provider_v2_integrity_audit_events WHERE scan_id = ?",
            Boolean.class, scan);
        assertFalse(Boolean.TRUE.equals(verified));
        assertThrows(IllegalArgumentException.class, () ->
            auditTrail.record(UUID.randomUUID(), "claim", null,
                ProviderReferenceV2AuditTrail.Outcome.DENIED, 9, 1));
    }

    @Test
    @Transactional
    void v13DefaultsOpenAndGlobalSnapshotCountsAllStores() {
        var state = repository.globalCutoverSnapshot();
        assertTrue(state.v1WritesAllowed());
        assertEquals(0, state.v1OnlyReferences());
        Scope a = seed();
        Scope b = seed();
        assertTrue(v1Writer.storeIfEnabled(a.binding, "V1-REFERENCE-A"));
        assertTrue(v2Writer().storeIfEnabled(b.binding, "V2-REFERENCE-B", b.actor));

        state = repository.globalCutoverSnapshot();
        assertTrue(state.v1WritesAllowed());
        assertEquals(1, state.v1OnlyReferences());
        assertEquals(1, state.versionTwoReferences());
        assertEquals(0, state.verifiedWithoutEscrow());
    }

    @Test
    @Transactional
    void policyRefusesClosingWhileEvenOneV1OnlyBindingExists() {
        Scope old = seed();
        assertTrue(v1Writer.storeIfEnabled(old.binding, "NEEDS-REWRAP"));
        assertThrows(DataAccessException.class, this::closeFence);
        // Any PostgreSQL statement error aborts this test transaction;
        // Spring rolls the whole transaction back after this assertion.
    }

    @Test
    @Transactional
    void policyClosesOnlyAfterV1RewrapAndNewV2WritesStillWork() {
        Scope old = seed();
        assertTrue(v1Writer.storeIfEnabled(old.binding, "REWRAPPED-REFERENCE"));
        assertTrue(v2Writer().storeIfEnabled(old.binding, "REWRAPPED-REFERENCE", old.actor));
        assertEquals(1, closeFence());
        var state = repository.globalCutoverSnapshot();
        assertFalse(state.v1WritesAllowed());
        assertEquals(0, state.v1OnlyReferences());
        assertEquals("REWRAPPED-REFERENCE", v2Writer().resolveForTrustedInquiry(old.binding));

        Scope fresh = seed();
        assertTrue(v2Writer().storeIfEnabled(fresh.binding, "NEW-V2-AFTER-CUTOVER", fresh.actor));
        assertTrue(repository.findScoped(fresh.binding.getId(), fresh.merchant, fresh.store,
            fresh.terminal, fresh.binding.getSaleKeyId(), Kind.TMS).isEmpty());

        Scope staleWriter = seed();
        // Old deployment version still attempting V1 cannot bypass the DB gate.
        assertThrows(DataAccessException.class,
            () -> v1Writer.storeIfEnabled(staleWriter.binding, "BLOCK-STALE-V1"));
    }

    @Test
    @Transactional
    void closedPolicyCannotBeReopenedEvenByDirectSql() {
        assertEquals(1, closeFence());
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            UPDATE pos_provider_reference_write_policy
            SET v1_writes_allowed = true,
                change_ticket = 'ATTEMPT_TO_REOPEN_FENCE',
                changed_at = now()
            WHERE singleton_id = 1
            """));
    }

    @Test
    @Transactional
    void policyRowCannotBeDeleted() {
        assertThrows(DataAccessException.class,
            () -> jdbc.update("DELETE FROM pos_provider_reference_write_policy WHERE singleton_id = 1"));
    }
}
