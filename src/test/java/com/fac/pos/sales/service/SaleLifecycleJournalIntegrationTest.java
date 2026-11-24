package com.fac.pos.sales.service;

import static com.fac.pos.sales.model.SaleLifecycle.Event.*;
import static com.fac.pos.sales.model.SaleLifecycle.Phase.*;
import static org.junit.jupiter.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false"
})
class SaleLifecycleJournalIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired NamedParameterJdbcTemplate named;
    @Autowired PlatformTransactionManager manager;
    private SaleLifecycleJournal journal;
    private SaleLifecycleJournal.Scope scope;
    private UUID actor;
    private static final Instant NOW = Instant.parse("2026-11-24T10:00:00Z");

    @BeforeEach
    void setup() {
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(), terminal = UUID.randomUUID();
        UUID sale = UUID.randomUUID();
        actor = UUID.randomUUID();
        Timestamp at = Timestamp.from(NOW);
        jdbc.update("INSERT INTO pos_merchants (id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,?,'ACTIVE',?,?)", merchant, "M-" + merchant, "Merchant", at, at);
        jdbc.update("INSERT INTO pos_stores (id,merchant_id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,?,?,'ACTIVE',?,?)", store, merchant, "S-" + store, "Store", at, at);
        jdbc.update("INSERT INTO pos_terminals (id,merchant_id,store_id,code,status,created_at,updated_at) " +
            "VALUES (?,?,?,?,'PENDING',?,?)", terminal, merchant, store, "T-" + terminal, at, at);
        jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) " +
            "VALUES (?,?,?,true,?,?)", actor, "journal-" + actor, "Operator", at, at);
        jdbc.update("""
            INSERT INTO pos_sale_idempotency_keys
            (id,merchant_id,store_id,terminal_id,client_transaction_id,payload_sha256,created_by_user_id,state,created_at,updated_at)
            VALUES (?,?,?,?,?,?,?,'RESERVED',?,?)
            """, sale, merchant, store, terminal, UUID.randomUUID(), "a".repeat(64), actor, at, at);
        scope = new SaleLifecycleJournal.Scope(merchant, store, terminal, sale);
        journal = fresh();
    }

    private SaleLifecycleJournal fresh() {
        return new SaleLifecycleJournal(named, manager, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private SaleLifecycleJournal.Command command(int version,
            com.fac.pos.sales.model.SaleLifecycle.Event event, UUID evidence) {
        return new SaleLifecycleJournal.Command(UUID.randomUUID(), version, actor, event, evidence);
    }

    @Test
    void durableReconstructionExactReplayAndStaleConflict() {
        assertEquals(AWAITING_PAYMENT, journal.read(scope).state().phase());
        var start = command(0, START_PAYMENT, null);
        assertEquals(1, journal.append(scope, start).version());
        assertEquals(PAYMENT_IN_PROGRESS, fresh().read(scope).state().phase());
        journal.append(scope, command(1, PAYMENT_UNKNOWN, null));
        assertEquals(RECONCILIATION_REQUIRED, fresh().read(scope).state().phase());
        var replay = fresh().append(scope, start);
        assertTrue(replay.duplicate());
        assertEquals(2, replay.version());
        assertEquals(RECONCILIATION_REQUIRED, replay.state().phase());
        assertThrows(IllegalStateException.class, () -> journal.append(scope,
            new SaleLifecycleJournal.Command(start.eventId(), 0, UUID.randomUUID(), START_PAYMENT, null)));
        assertThrows(IllegalStateException.class, () -> journal.append(scope, command(0, START_PAYMENT, null)));
        assertThrows(IllegalStateException.class, () -> journal.append(scope, command(2, START_PAYMENT, null)));
        assertThrows(IllegalArgumentException.class, () -> command(2, VERIFIED_FULL_PAYMENT, null));
        var paid = journal.append(scope, command(2, VERIFIED_FULL_PAYMENT, UUID.randomUUID()));
        assertEquals(AWAITING_RECORDING, paid.state().phase());
        assertEquals(3, fresh().read(scope).version());
        assertThrows(IllegalStateException.class, () -> journal.read(new SaleLifecycleJournal.Scope(
            scope.merchantId(), scope.storeId(), UUID.randomUUID(), scope.saleKeyId())));
    }

    @Test
    void uncertaintyCreatesExactlyOneCaseOutboxAndAuditAcrossReplayAndLaterFailures() {
        journal.append(scope, command(0, START_PAYMENT, null));
        var ambiguous = command(1, PAYMENT_UNKNOWN, null);
        journal.append(scope, ambiguous);
        assertTrue(fresh().append(scope, ambiguous).duplicate());
        journal.append(scope, command(2, VERIFIED_FULL_PAYMENT, UUID.randomUUID()));
        journal.append(scope, command(3, START_RECORDING, null));
        journal.append(scope, command(4, VERIFIED_RECORDING_REJECTED, UUID.randomUUID()));
        assertEquals("PAYMENT_UNCERTAIN", jdbc.queryForObject(
            "SELECT reason_code FROM pos_sale_reconciliation_cases WHERE sale_key_id=?", String.class, scope.saleKeyId()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_sale_sync_outbox o JOIN pos_sale_reconciliation_cases c
                ON c.id=o.reconciliation_case_id WHERE c.sale_key_id=? AND o.delivery_state='PENDING'
            """, Integer.class, scope.saleKeyId()));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_audit_events a JOIN pos_sale_reconciliation_cases c
                ON c.id=a.subject_id WHERE c.sale_key_id=? AND a.action='SALE_RECONCILIATION_OPENED'
            """, Integer.class, scope.saleKeyId()));
        assertEquals(RECONCILIATION_REQUIRED, fresh().read(scope).state().phase());
    }

    @Test
    void missingLegacyOutboxRollsBackJournalAppendRatherThanClaimingSuccess() {
        journal.append(scope, command(0, START_PAYMENT, null));
        jdbc.update("""
            INSERT INTO pos_sale_reconciliation_cases
            (id,merchant_id,store_id,terminal_id,sale_key_id,opened_by_user_id,reason_code,status,created_at)
            VALUES (?,?,?,?,?,?,'DEVICE_RECOVERY','OPEN',?)
            """, UUID.randomUUID(), scope.merchantId(), scope.storeId(), scope.terminalId(),
            scope.saleKeyId(), actor, Timestamp.from(NOW));
        assertThrows(IllegalStateException.class, () -> journal.append(scope, command(1, PAYMENT_UNKNOWN, null)));
        assertEquals(1, fresh().read(scope).version());
        assertEquals(PAYMENT_IN_PROGRESS, fresh().read(scope).state().phase());
    }

    @Test
    void receiptAndSyncReasonsAreNotPaymentDeclines() {
        journal.append(scope, command(0, START_PAYMENT, null));
        journal.append(scope, command(1, VERIFIED_FULL_PAYMENT, UUID.randomUUID()));
        journal.append(scope, command(2, START_RECORDING, null));
        journal.append(scope, command(3, VERIFIED_RECORDED, UUID.randomUUID()));
        journal.append(scope, command(4, START_RECEIPT, null));
        journal.append(scope, command(5, RECEIPT_UNKNOWN, null));
        assertEquals("RECEIPT_UNCERTAIN", jdbc.queryForObject(
            "SELECT reason_code FROM pos_sale_reconciliation_cases WHERE sale_key_id=?", String.class, scope.saleKeyId()));
        journal.append(scope, command(6, VERIFIED_RECEIPT_ISSUED, UUID.randomUUID()));
        journal.append(scope, command(7, START_SYNC, null));
        journal.append(scope, command(8, SYNC_UNKNOWN, null));
        assertEquals(RECONCILIATION_REQUIRED, fresh().read(scope).state().phase());
        assertEquals("RECEIPT_UNCERTAIN", jdbc.queryForObject(
            "SELECT reason_code FROM pos_sale_reconciliation_cases WHERE sale_key_id=?", String.class, scope.saleKeyId()));
    }

    @Test
    void verifiedPaymentDeclineAloneDoesNotCreateReconciliationIntent() {
        journal.append(scope, command(0, START_PAYMENT, null));
        journal.append(scope, command(1, VERIFIED_PAYMENT_DECLINED, UUID.randomUUID()));
        assertEquals(0, jdbc.queryForObject(
            "SELECT count(*) FROM pos_sale_reconciliation_cases WHERE sale_key_id=?", Integer.class, scope.saleKeyId()));
        assertEquals(PAYMENT_DECLINED, journal.read(scope).state().phase());
    }

    @Test
    void immutableSqlRowsRejectMutationAndTruncate() {
        journal.append(scope, command(0, START_PAYMENT, null));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "UPDATE pos_sale_lifecycle_events SET event_type='PAYMENT_UNKNOWN' WHERE sale_key_id=?", scope.saleKeyId()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "DELETE FROM pos_sale_lifecycle_events WHERE sale_key_id=?", scope.saleKeyId()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.execute("TRUNCATE pos_sale_lifecycle_events"));
        assertEquals(1, fresh().read(scope).version());
    }

    @Test
    void competingWritersAtSameVersionHaveExactlyOneWinner() throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<Boolean> contender = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("start timeout");
            try {
                fresh().append(scope, command(0, START_PAYMENT, null));
                return true;
            } catch (IllegalStateException conflict) {
                return false;
            }
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var left = executor.submit(contender);
            var right = executor.submit(contender);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            assertNotEquals(left.get(20, TimeUnit.SECONDS), right.get(20, TimeUnit.SECONDS));
        }
        assertEquals(1, journal.read(scope).version());
    }
}
