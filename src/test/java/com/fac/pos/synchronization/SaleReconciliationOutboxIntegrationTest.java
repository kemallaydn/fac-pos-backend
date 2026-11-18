package com.fac.pos.synchronization;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.audit.repository.PosAuditEventRepository;
import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import com.fac.pos.synchronization.entity.SaleSyncOutbox;
import com.fac.pos.synchronization.port.AcquirerStatusProbe;
import com.fac.pos.synchronization.port.TmsStatusProbe;
import com.fac.pos.synchronization.port.ReconciliationProbeContext;
import com.fac.pos.synchronization.service.SaleStatusInquiryService;
import com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository;
import com.fac.pos.synchronization.repository.SaleSyncOutboxRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Real PostgreSQL / Flyway V9 / JPA validation. No external provider calls. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false"
})
class SaleReconciliationOutboxIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired SaleIdempotencyKeyRepository keys;
    @Autowired SaleReconciliationCaseRepository cases;
    @Autowired SaleSyncOutboxRepository outbox;
    @Autowired PosAuditService audit;
    @Autowired PosAuditEventRepository audits;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired AcquirerStatusProbe acquiringProbe;
    @Autowired TmsStatusProbe tmsProbe;
    @Autowired SaleStatusInquiryService statusInquiry;


    private record Scope(UUID merchant, UUID store, UUID terminal, UUID actor,
                         UUID clientTransaction, UUID saleKey, Instant createdAt) {}

    private Scope seed() {
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
        UUID terminal = UUID.randomUUID(), actor = UUID.randomUUID();
        UUID clientTransaction = UUID.randomUUID(), key = UUID.randomUUID();
        Instant instant = Instant.parse("2026-11-16T12:00:00Z");
        Timestamp timestamp = Timestamp.from(instant);
        String token = merchant.toString().substring(0, 8);
        jdbc.update("INSERT INTO pos_merchants (id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,?,'ACTIVE',?,?)", merchant, "M-" + token, "Merchant", timestamp, timestamp);
        jdbc.update("INSERT INTO pos_stores (id,merchant_id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,'S','Store','ACTIVE',?,?)", store, merchant, timestamp, timestamp);
        jdbc.update("INSERT INTO pos_terminals (id,merchant_id,store_id,code,status,created_at,updated_at) " +
            "VALUES (?,?,?,'T','PENDING',?,?)", terminal, merchant, store, timestamp, timestamp);
        jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) " +
            "VALUES (?,?,'Tester',true,?,?)", actor, "test-" + token, timestamp, timestamp);
        assertEquals(1, keys.insertIfAbsent(key, merchant, store, terminal,
            clientTransaction, "a".repeat(64), actor, instant));
        return new Scope(merchant, store, terminal, actor, clientTransaction, key, instant);
    }

    @Test
    void springWiresFailClosedProviderProbesAndDefaultDeniedInquiry() {
        var scope = new ReconciliationProbeContext(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(), UUID.randomUUID());
        assertEquals(AcquirerStatusProbe.Observation.UNKNOWN, acquiringProbe.lookup(scope));
        assertEquals(TmsStatusProbe.Observation.UNKNOWN, tmsProbe.lookup(scope));
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () ->
            statusInquiry.inquire("unverified", scope.merchantId(), scope.storeId(), UUID.randomUUID()));
    }

    @Test
    @Transactional
    void firstIntakePersistsOneCaseOnePendingEventAndOneAudit() {
        Scope scope = seed();
        UUID caseId = UUID.randomUUID();
        assertEquals(1, cases.insertIfAbsent(caseId, scope.merchant, scope.store, scope.terminal,
            scope.saleKey, scope.actor, "TMS_UNCERTAIN", scope.createdAt));
        assertEquals(0, cases.insertIfAbsent(UUID.randomUUID(), scope.merchant, scope.store, scope.terminal,
            scope.saleKey, scope.actor, "PAYMENT_UNCERTAIN", scope.createdAt));

        var saved = cases.findByMerchantIdAndSaleKeyId(scope.merchant, scope.saleKey).orElseThrow();
        assertEquals(caseId, saved.getId());
        assertEquals(SaleReconciliationCase.Reason.TMS_UNCERTAIN, saved.getReason());
        assertEquals(SaleReconciliationCase.Status.OPEN, saved.getStatus());

        assertEquals(1, outbox.insertPendingIfAbsent(UUID.randomUUID(), scope.merchant,
            scope.store, scope.terminal, caseId, scope.createdAt));
        assertEquals(0, outbox.insertPendingIfAbsent(UUID.randomUUID(), scope.merchant,
            scope.store, scope.terminal, caseId, scope.createdAt));
        var event = outbox.findByMerchantIdAndReconciliationCaseIdAndEventType(
            scope.merchant, caseId, SaleSyncOutbox.EventType.RECONCILIATION_REQUESTED).orElseThrow();
        assertEquals(SaleSyncOutbox.DeliveryState.PENDING, event.getDeliveryState());

        audit.record(scope.merchant, scope.store, scope.terminal, scope.actor,
            "SALE_RECONCILIATION_OPENED", caseId, null);
        assertEquals(1, audits.findByMerchantIdOrderByCreatedAtDesc(scope.merchant).size());
    }

    @Test
    @Transactional
    void openCaseInventoryIsScopedToMerchantStoreAndPersistsAcrossQueries() {
        Scope authorized = seed();
        Scope otherMerchant = seed();
        UUID firstCase = UUID.randomUUID();
        UUID otherCase = UUID.randomUUID();

        assertEquals(1, cases.insertIfAbsent(firstCase, authorized.merchant,
            authorized.store, authorized.terminal, authorized.saleKey,
            authorized.actor, "TMS_UNCERTAIN", authorized.createdAt));
        assertEquals(1, cases.insertIfAbsent(otherCase, otherMerchant.merchant,
            otherMerchant.store, otherMerchant.terminal, otherMerchant.saleKey,
            otherMerchant.actor, "DEVICE_RECOVERY", otherMerchant.createdAt));

        var own = cases.findByMerchantIdAndStoreIdAndStatus(
            authorized.merchant, authorized.store, SaleReconciliationCase.Status.OPEN,
            PageRequest.of(0, 1));
        assertEquals(1, own.getNumberOfElements());
        assertEquals(firstCase, own.getContent().getFirst().getId());
        assertFalse(own.hasNext());

        var wrongStore = cases.findByMerchantIdAndStoreIdAndStatus(
            authorized.merchant, otherMerchant.store, SaleReconciliationCase.Status.OPEN,
            PageRequest.of(0, 10));
        assertTrue(wrongStore.isEmpty());
    }

    @Test
    void rollbackOfCaseAndAuditNeverLeavesOrphanedOutbox() {
        Scope scope = new TransactionTemplate(transactionManager).execute(status -> seed());
        UUID caseId = UUID.randomUUID();
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
            assertEquals(1, cases.insertIfAbsent(caseId, scope.merchant, scope.store, scope.terminal,
                scope.saleKey, scope.actor, "DEVICE_RECOVERY", scope.createdAt));
            assertEquals(1, outbox.insertPendingIfAbsent(UUID.randomUUID(), scope.merchant,
                scope.store, scope.terminal, caseId, scope.createdAt));
            audit.record(scope.merchant, scope.store, scope.terminal, scope.actor,
                "SALE_RECONCILIATION_OPENED", caseId, null);
            throw new IllegalStateException("simulate failure before commit");
        }));

        assertTrue(cases.findByMerchantIdAndSaleKeyId(scope.merchant, scope.saleKey).isEmpty());
        assertTrue(outbox.findByMerchantIdAndReconciliationCaseIdAndEventType(
            scope.merchant, caseId, SaleSyncOutbox.EventType.RECONCILIATION_REQUESTED).isEmpty());
        assertTrue(audits.findByMerchantIdOrderByCreatedAtDesc(scope.merchant).isEmpty());
    }
}
