package com.fac.pos.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class PosSchemaMigrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void migrationEnforcesTenantStoreAndMemberBoundaries() throws Exception {
        Flyway.configure()
            .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
            .locations("classpath:db/migration")
            .load().migrate();

        UUID merchantA = UUID.randomUUID();
        UUID merchantB = UUID.randomUUID();
        UUID storeA = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        UUID membership = UUID.randomUUID();
        String timestamp = "2026-01-01T00:00:00Z";

        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("INSERT INTO pos_merchants VALUES ('" + merchantA +
                "','A','Merchant A','ACTIVE','" + timestamp + "','" + timestamp + "')");
            statement.execute("INSERT INTO pos_merchants VALUES ('" + merchantB +
                "','B','Merchant B','ACTIVE','" + timestamp + "','" + timestamp + "')");
            statement.execute("INSERT INTO pos_stores VALUES ('" + storeA +
                "','" + merchantA + "','S1','Store 1','ACTIVE','" + timestamp + "','" + timestamp + "')");
            statement.execute("INSERT INTO pos_users VALUES ('" + user +
                "','identity-1','User 1',true,'" + timestamp + "','" + timestamp + "')");
            statement.execute("INSERT INTO pos_merchant_memberships VALUES ('" + membership +
                "','" + merchantA + "','" + user + "','CASHIER',true,'" + timestamp + "','" + timestamp + "')");

            var wrongTerminal = "INSERT INTO pos_terminals VALUES ('" + UUID.randomUUID() +
                "','" + merchantB + "','" + storeA + "','POS-1','ACTIVE','" + timestamp + "','" + timestamp + "')";
            SQLException terminalError = assertThrows(SQLException.class, () -> statement.execute(wrongTerminal));
            assertEquals("23503", terminalError.getSQLState());

            var wrongAssignment = "INSERT INTO pos_store_assignments VALUES ('" + UUID.randomUUID() +
                "','" + merchantB + "','" + storeA + "','" + user +
                "',true,'" + timestamp + "','" + timestamp + "')";
            SQLException assignmentError = assertThrows(SQLException.class, () -> statement.execute(wrongAssignment));
            assertEquals("23503", assignmentError.getSQLState());

            statement.execute("INSERT INTO pos_store_assignments VALUES ('" + UUID.randomUUID() +
                "','" + merchantA + "','" + storeA + "','" + user +
                "',true,'" + timestamp + "','" + timestamp + "')");
        }
    }
}
