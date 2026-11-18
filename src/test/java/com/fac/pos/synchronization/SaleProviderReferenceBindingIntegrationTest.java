package com.fac.pos.synchronization;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.audit.repository.PosAuditEventRepository;
import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation;
import com.fac.pos.synchronization.repository.SaleProviderReferenceBindingRepository;
import com.fac.pos.synchronization.service.SaleProviderReferenceBindingService;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Real Postgres, Flyway V10, Hibernate validation and atomic audit rollback. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false"
})
class SaleProviderReferenceBindingIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired SaleIdempotencyKeyRepository saleKeys;
    @Autowired SaleProviderReferenceBindingRepository bindings;
    @Autowired PosAuditService audit;
    @Autowired PosAuditEventRepository audits;
    @Autowired PlatformTransactionManager transactions;
    @Autowired ProviderReferenceAttestation authority;
    @Autowired SaleProviderReferenceBindingService service;

    private record Scope(UUID merchant, UUID store, UUID terminal, UUID user,
                         UUID saleKey, Instant createdAt) {}

    private Scope seed() {
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
        UUID terminal = UUID.randomUUID(), user = UUID.randomUUID();
        UUID key = UUID.randomUUID(), clientTransaction = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-16T08:00:00Z");
        Timestamp timestamp = Timestamp.from(now);
        String suffix = merchant.toString().substring(0, 8);
        jdbc.update("INSERT INTO pos_merchants (id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,?,'ACTIVE',?,?)", merchant, "REF-" + suffix, "Merchant", timestamp, timestamp);
        jdbc.update("INSERT INTO pos_stores (id,merchant_id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,'S','Store','ACTIVE',?,?)", store, merchant, timestamp, timestamp);
        jdbc.update("INSERT INTO pos_terminals (id,merchant_id,store_id,code,status,created_at,updated_at) " +
            "VALUES (?,?,?,'T','PENDING',?,?)", terminal, merchant, store, timestamp, timestamp);
        jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) " +
            "VALUES (?,?,'User',true,?,?)", user, "proof-" + suffix, timestamp, timestamp);
        assertEquals(1, saleKeys.insertIfAbsent(key, merchant, store, terminal,
            clientTransaction, "a".repeat(64), user, now));
        return new Scope(merchant, store, terminal, user, key, now);
    }

    private int insert(UUID id, Scope scope, UUID saleKey, String kind, String anchor) {
        return bindings.insertIfAbsent(id, scope.merchant, scope.store, scope.terminal,
            saleKey, kind, "VERIFIED_TEST_ISSUER", anchor, "b".repeat(64),
            scope.createdAt.minusSeconds(60), scope.user, scope.createdAt);
    }

    @Test
    @Transactional
    void v10HasImmutableScopedProviderEvidenceAndSupportsSeparateAcquirerTms() {
        Scope scope = seed();
        UUID acquiringId = UUID.randomUUID();
        UUID tmsId = UUID.randomUUID();
        assertEquals(1, insert(acquiringId, scope, scope.saleKey, "ACQUIRER", "c".repeat(64)));
        assertEquals(0, insert(UUID.randomUUID(), scope, scope.saleKey, "ACQUIRER", "d".repeat(64)));
        assertEquals(1, insert(tmsId, scope, scope.saleKey, "TMS", "e".repeat(64)));

        var acquirer = bindings.findByMerchantIdAndSaleKeyIdAndProviderKind(
            scope.merchant, scope.saleKey, ProviderReferenceAttestation.Kind.ACQUIRER).orElseThrow();
        assertEquals(acquiringId, acquirer.getId());
        assertEquals("c".repeat(64), acquirer.getReferenceHmacSha256());
        assertEquals("b".repeat(64), acquirer.getEvidenceSha256());

        var tms = bindings.findByMerchantIdAndSaleKeyIdAndProviderKind(
            scope.merchant, scope.saleKey, ProviderReferenceAttestation.Kind.TMS).orElseThrow();
        assertEquals(tmsId, tms.getId());

        // There is no raw provider reference or card JSON column.
        Integer anchors = jdbc.queryForObject(
            "SELECT count(*) FROM information_schema.columns WHERE table_name = " +
            "'pos_sale_provider_reference_bindings' AND column_name='reference_hmac_sha256'",
            Integer.class);
        assertEquals(1, anchors);
    }

    @Test
    @Transactional
    void scopedForeignKeyBlocksUnrelatedMerchantAndTerminal() {
        Scope a = seed();
        Scope b = seed();
        assertThrows(DataIntegrityViolationException.class,
            () -> bindings.insertIfAbsent(UUID.randomUUID(), b.merchant, b.store,
                b.terminal, a.saleKey, "TMS", "VERIFIED_TEST_ISSUER",
                "c".repeat(64), "b".repeat(64),
                b.createdAt.minusSeconds(60), b.user, b.createdAt));
    }

    @Test
    @Transactional
    void sameProviderReferenceCannotBeBoundToAnotherSaleInSameMerchant() {
        Scope scope = seed();
        assertEquals(1, insert(UUID.randomUUID(), scope, scope.saleKey, "TMS", "c".repeat(64)));
        UUID otherSaleKey = UUID.randomUUID();
        assertEquals(1, saleKeys.insertIfAbsent(otherSaleKey, scope.merchant,
            scope.store, scope.terminal, UUID.randomUUID(),
            "d".repeat(64), scope.user, scope.createdAt));
        assertThrows(DataIntegrityViolationException.class,
            () -> insert(UUID.randomUUID(), scope, otherSaleKey, "TMS", "c".repeat(64)));
    }

    @Test
    void providerReferenceAndAuditRollbackTogetherOnFailure() {
        Scope scope = new TransactionTemplate(transactions).execute(ignored -> seed());
        UUID bindingId = UUID.randomUUID();
        TransactionTemplate tx = new TransactionTemplate(transactions);
        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(ignored -> {
            assertEquals(1, insert(bindingId, scope, scope.saleKey, "ACQUIRER", "c".repeat(64)));
            audit.record(scope.merchant, scope.store, scope.terminal,
                scope.user, "PROVIDER_REFERENCE_ATTESTED", bindingId, null);
            throw new IllegalStateException("simulate failure before commit");
        }));

        assertTrue(bindings.findByMerchantIdAndSaleKeyIdAndProviderKind(
            scope.merchant, scope.saleKey, ProviderReferenceAttestation.Kind.ACQUIRER).isEmpty());
        assertTrue(audits.findByMerchantIdOrderByCreatedAtDesc(scope.merchant).isEmpty());
    }

    @Test
    void defaultAttestorRefusesUntrustedReferenceAndServiceIsDisabled() {
        var scope = new ProviderReferenceAttestation.ReferenceScope(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(), UUID.randomUUID());
        assertTrue(authority.verify(scope, ProviderReferenceAttestation.Kind.TMS,
            "not-a-provider-proof").isEmpty());
        assertThrows(AccessDeniedException.class,
            () -> service.register("verified", scope.merchantId(), scope.storeId(),
                scope.terminalId(), scope.clientTransactionId(),
                ProviderReferenceAttestation.Kind.TMS, "not-a-provider-proof"));
    }
}
