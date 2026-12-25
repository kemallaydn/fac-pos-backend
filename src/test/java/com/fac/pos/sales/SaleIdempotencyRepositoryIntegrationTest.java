package com.fac.pos.sales;

import static org.junit.jupiter.api.Assertions.*;
import com.fac.pos.sales.service.SaleIdempotencyService;
import com.fac.pos.sales.service.SaleIdempotencyConflictException;
import org.springframework.security.access.AccessDeniedException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.fac.pos.sales.entity.SaleReservationState;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Exercises the real Spring Data/Hibernate native query against PostgreSQL,
 * rather than duplicating only the raw SQL in the schema migration test.
 * It does NOT create a sale or invoke the payment provider.
 */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.sales.reservation-enabled=true"
})
class SaleIdempotencyRepositoryIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired private SaleIdempotencyKeyRepository keys;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private SaleIdempotencyService reservations;

    @Test
    @Transactional
    void nativeConflictInsertAndEntityRoundTripReturnWinningReservation() {
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID terminal = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        UUID otherCashier = UUID.randomUUID();
        UUID clientTx = UUID.randomUUID();
        UUID originalId = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-15T00:00:00Z");
        Timestamp jdbcNow = Timestamp.from(now);

        jdbc.update("INSERT INTO pos_merchants (id,code,name,status,created_at,updated_at) " +
            "VALUES (?,'M','Merchant','ACTIVE',?,?)", merchant, jdbcNow, jdbcNow);
        jdbc.update("INSERT INTO pos_stores (id,merchant_id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,'S','Store','ACTIVE',?,?)", store, merchant, jdbcNow, jdbcNow);
        jdbc.update("INSERT INTO pos_terminals (id,merchant_id,store_id,code,status,created_at,updated_at) " +
            "VALUES (?,?,?,'T','PENDING',?,?)", terminal, merchant, store, jdbcNow, jdbcNow);
        jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) " +
            "VALUES (?,'repository-test','Operator',true,?,?)", user, jdbcNow, jdbcNow);
        jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) " +
            "VALUES (?,'repository-other','Other Cashier',true,?,?)",
            otherCashier, jdbcNow, jdbcNow);

        assertEquals(1, keys.insertIfAbsent(originalId, merchant, store, terminal,
            clientTx, "a".repeat(64), user, now));
        assertEquals(0, keys.insertIfAbsent(UUID.randomUUID(), merchant, store, terminal,
            clientTx, "b".repeat(64), user, now));
        // A distinct, valid cashier with the SAME transaction UUID must not
        // overwrite the first request's actor, even with identical content.
        assertEquals(0, keys.insertIfAbsent(UUID.randomUUID(), merchant, store, terminal,
            clientTx, "a".repeat(64), otherCashier, now));

        var reserved = keys.findByMerchantIdAndClientTransactionId(merchant, clientTx).orElseThrow();
        assertEquals(originalId, reserved.getId());
        assertEquals(store, reserved.getStoreId());
        assertEquals(terminal, reserved.getTerminalId());
        assertEquals("a".repeat(64), reserved.getPayloadSha256());
        assertEquals(user, reserved.getCreatedByUserId());
        assertEquals(clientTx, reserved.getClientTransactionId());
        assertEquals(merchant, reserved.getMerchantId());
        assertEquals(SaleReservationState.RESERVED, reserved.getState());
    }

    @Test
    void concurrentAuthorizedServiceReservationsExposeOneWinnerAndOriginalActorOnly() throws Exception {
        // Deliberately synthetic activation evidence in this disposable DB:
        // no real terminal, provider, key trust or payment is exercised.
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID terminal = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UUID auditor = UUID.randomUUID();
        UUID challenge = UUID.randomUUID();
        UUID key = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.now().minusSeconds(10));
        Timestamp expiry = Timestamp.from(Instant.now().plusSeconds(3600));
        jdbc.update("INSERT INTO pos_merchants (id,code,name,status,created_at,updated_at) VALUES (?,'RACE','Race','ACTIVE',?,?)", merchant, now, now);
        jdbc.update("INSERT INTO pos_stores (id,merchant_id,code,name,status,created_at,updated_at) VALUES (?,?,'RACE','Race','ACTIVE',?,?)", store, merchant, now, now);
        jdbc.update("INSERT INTO pos_terminals (id,merchant_id,store_id,code,status,created_at,updated_at) VALUES (?,?,?,'RACE','ACTIVE',?,?)", terminal, merchant, store, now, now);
        for (UUID user : java.util.List.of(actor, other, auditor)) {
            jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) VALUES (?,?, 'Synthetic',true,?,?)",
                user, "synthetic-"+user, now, now);
            jdbc.update("INSERT INTO pos_merchant_memberships (id,merchant_id,user_id,role,active,created_at,updated_at) VALUES (?,?,?,?,true,?,?)",
                UUID.randomUUID(), merchant, user, user.equals(auditor) ? "AUDITOR" : "CASHIER", now, now);
            jdbc.update("INSERT INTO pos_store_assignments (id,merchant_id,store_id,user_id,active,created_at,updated_at) VALUES (?,?,?,?,true,?,?)",
                UUID.randomUUID(), merchant, store, user, now, now);
        }
        jdbc.update("""
            INSERT INTO pos_terminal_enrollment_challenges
                (id,merchant_id,store_id,terminal_id,issued_by_user_id,nonce_sha256,issued_at,expires_at,consumed_at,verified_key_fingerprint_sha256)
                VALUES (?,?,?,?,?,?,?,?,?,?)
            """, challenge, merchant, store, terminal, actor, "b".repeat(64), now, expiry, now, "a".repeat(64));
        jdbc.update("""
            INSERT INTO pos_terminal_trusted_device_keys
                (id,merchant_id,store_id,terminal_id,public_key_spki_base64,key_fingerprint_sha256,attestation_issuer,attestation_evidence_sha256,approved_by_user_id,attested_at,expires_at,created_at)
                VALUES (?,?,?,?,'TEST_SPKI',?,'TEST_ISSUER',?,?,?,?,?)
            """, key, merchant, store, terminal, "a".repeat(64), "c".repeat(64), actor, now, expiry, now);
        jdbc.update("""
            INSERT INTO pos_terminal_activation_records
                (id,merchant_id,store_id,terminal_id,challenge_id,trusted_key_id,activated_by_user_id,provider_issuer,provider_receipt_sha256,credential_expires_at,activated_at)
                VALUES (?,?,?,?,?,?,?,'TEST_PROVIDER',?,?,?)
            """, UUID.randomUUID(), merchant, store, terminal, challenge, key, actor, "d".repeat(64), expiry, now);

        try (var executor = Executors.newFixedThreadPool(2)) {
            for (int attempt = 0; attempt < 12; attempt++) {
                UUID tx = UUID.randomUUID();
                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch start = new CountDownLatch(1);
                java.util.concurrent.Callable<SaleIdempotencyService.Reservation> reserve = () -> {
                    ready.countDown();
                    assertTrue(start.await(10, TimeUnit.SECONDS));
                    return reservations.reserve("synthetic-"+actor, merchant, store, terminal, tx, "a".repeat(64));
                };
                var a = executor.submit(reserve);
                var b = executor.submit(reserve);
                assertTrue(ready.await(10, TimeUnit.SECONDS));
                start.countDown();
                var first = a.get(15, TimeUnit.SECONDS);
                var second = b.get(15, TimeUnit.SECONDS);
                assertNotEquals(first.duplicate(), second.duplicate());
                assertEquals(first.reservationId(), second.reservationId());
                assertEquals(tx, first.clientTransactionId());
                assertEquals(SaleReservationState.RESERVED, second.state());
                assertThrows(SaleIdempotencyConflictException.class, () -> reservations.reserve(
                    "synthetic-"+other, merchant, store, terminal, tx, "a".repeat(64)));
                assertThrows(SaleIdempotencyConflictException.class, () -> reservations.reserve(
                    "synthetic-"+actor, merchant, store, terminal, tx, "b".repeat(64)));
                assertThrows(AccessDeniedException.class, () -> reservations.reserve(
                    "synthetic-"+auditor, merchant, store, terminal, tx, "a".repeat(64)));
                assertEquals(1L, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM pos_sale_idempotency_keys WHERE merchant_id=? AND client_transaction_id=?",
                    Long.class, merchant, tx));
                assertEquals(actor, keys.findByMerchantIdAndClientTransactionId(merchant, tx).orElseThrow().getCreatedByUserId());
            }
        }
    }
}
