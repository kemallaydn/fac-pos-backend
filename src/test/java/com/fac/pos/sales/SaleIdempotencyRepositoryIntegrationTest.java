package com.fac.pos.sales;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
    "identity.login.security.filter-enabled=false"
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
}
