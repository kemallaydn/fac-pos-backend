package com.fac.pos.sales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Exercises the actual V8 PostgreSQL UNIQUE + composite FK contract. */
@Testcontainers
class SaleIdempotencySchemaTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Test
    void merchantWideUniqueKeyAndTerminalScopeAreEnforcedByPostgres() throws Exception {
        Flyway.configure()
            .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
            .locations("classpath:db/migration")
            .load().migrate();

        UUID merchantA = UUID.randomUUID();
        UUID merchantB = UUID.randomUUID();
        UUID storeA = UUID.randomUUID();
        UUID storeB = UUID.randomUUID();
        UUID terminalA = UUID.randomUUID();
        UUID terminalB = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID clientTx = UUID.randomUUID();
        String stamp = "2026-11-15T00:00:00Z";

        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement()) {
            statement.execute(("INSERT INTO pos_merchants (id, code, name, status, created_at, updated_at)" +
                " VALUES ('%s','MA','Merchant A','ACTIVE','%s','%s')").formatted(merchantA, stamp, stamp));
            statement.execute(("INSERT INTO pos_merchants (id, code, name, status, created_at, updated_at)" +
                " VALUES ('%s','MB','Merchant B','ACTIVE','%s','%s')").formatted(merchantB, stamp, stamp));
            statement.execute(("INSERT INTO pos_stores (id, merchant_id, code, name, status, created_at, updated_at)" +
                " VALUES ('%s','%s','SA','Store A','ACTIVE','%s','%s')").formatted(storeA, merchantA, stamp, stamp));
            statement.execute(("INSERT INTO pos_stores (id, merchant_id, code, name, status, created_at, updated_at)" +
                " VALUES ('%s','%s','SB','Store B','ACTIVE','%s','%s')").formatted(storeB, merchantB, stamp, stamp));
            statement.execute(("INSERT INTO pos_terminals (id, merchant_id, store_id, code, status, created_at, updated_at)" +
                " VALUES ('%s','%s','%s','TA','PENDING','%s','%s')").formatted(
                    terminalA, merchantA, storeA, stamp, stamp));
            statement.execute(("INSERT INTO pos_terminals (id, merchant_id, store_id, code, status, created_at, updated_at)" +
                " VALUES ('%s','%s','%s','TB','PENDING','%s','%s')").formatted(
                    terminalB, merchantB, storeB, stamp, stamp));
            statement.execute(("INSERT INTO pos_users (id, identity_id, display_name, active, created_at, updated_at)" +
                " VALUES ('%s','identity-006','Operator',true,'%s','%s')").formatted(actor, stamp, stamp));

            // Two submissions by the same merchant must not create two keys.
            assertEquals(1, statement.executeUpdate(insert(
                UUID.randomUUID(), merchantA, storeA, terminalA, clientTx, actor,
                "a".repeat(64), stamp, true)));
            assertEquals(0, statement.executeUpdate(insert(
                UUID.randomUUID(), merchantA, storeA, terminalA, clientTx, actor,
                "b".repeat(64), stamp, true)));
            try (var found = statement.executeQuery(
                    "SELECT payload_sha256 FROM pos_sale_idempotency_keys WHERE merchant_id='" +
                    merchantA + "' AND client_transaction_id='" + clientTx + "'")) {
                assertTrue(found.next());
                assertEquals("a".repeat(64), found.getString(1));
            }

            // Different merchants may use the same UUID independently.
            assertEquals(1, statement.executeUpdate(insert(
                UUID.randomUUID(), merchantB, storeB, terminalB, clientTx, actor,
                "c".repeat(64), stamp, false)));

            // Tenant and terminal scope cannot be crossed through crafted input.
            SQLException wrongTerminalScope = assertThrows(SQLException.class, () ->
                statement.executeUpdate(insert(UUID.randomUUID(), merchantA, storeA,
                    terminalB, UUID.randomUUID(), actor, "a".repeat(64), stamp, false)));
            assertEquals("23503", wrongTerminalScope.getSQLState());

            SQLException invalidDigest = assertThrows(SQLException.class, () ->
                statement.executeUpdate(insert(UUID.randomUUID(), merchantA, storeA,
                    terminalA, UUID.randomUUID(), actor, "BAD", stamp, false)));
            assertEquals("23514", invalidDigest.getSQLState());
        }
    }

    private static String insert(UUID id, UUID merchantId, UUID storeId, UUID terminalId,
            UUID tx, UUID userId, String digest, String stamp, boolean ignoreDuplicate) {
        return ("""
            INSERT INTO pos_sale_idempotency_keys
              (id, merchant_id, store_id, terminal_id, client_transaction_id,
               payload_sha256, created_by_user_id, state, created_at, updated_at)
            VALUES ('%s','%s','%s','%s','%s','%s','%s','RESERVED','%s','%s')
            """).formatted(id, merchantId, storeId, terminalId, tx, digest, userId, stamp, stamp)
            + (ignoreDuplicate ? " ON CONFLICT (merchant_id, client_transaction_id) DO NOTHING" : "");
    }
}
