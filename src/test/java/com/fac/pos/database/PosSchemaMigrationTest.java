package com.fac.pos.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class PosSchemaMigrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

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
    @Test
    void v7ActivationEvidenceIsTenantBoundAndUniqueOnRealPostgresql() throws Exception {
        Flyway.configure()
            .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
            .locations("classpath:db/migration")
            .load().migrate();

        UUID merchant = UUID.randomUUID();
        UUID wrongMerchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID terminal = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        UUID challenge = UUID.randomUUID();
        UUID key = UUID.randomUUID();
        String created = "2026-01-01T00:00:00Z";
        String expires = "2026-02-01T00:00:00Z";
        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var stmt = connection.createStatement()) {
            stmt.execute(("INSERT INTO pos_merchants VALUES ('%s','MA','Merchant Activation'," +
                "'ACTIVE','%s','%s')").formatted(merchant, created, created));
            stmt.execute(("INSERT INTO pos_merchants VALUES ('%s','MB','Other Merchant'," +
                "'ACTIVE','%s','%s')").formatted(wrongMerchant, created, created));
            stmt.execute(("INSERT INTO pos_stores VALUES ('%s','%s','STORE','Store'," +
                "'ACTIVE','%s','%s')").formatted(store, merchant, created, created));
            stmt.execute(("INSERT INTO pos_users VALUES ('%s','activation-%s','Operator'," +
                "true,'%s','%s')").formatted(user, user, created, created));
            stmt.execute(("INSERT INTO pos_terminals VALUES ('%s','%s','%s','POS-ACT'," +
                "'PENDING','%s','%s')").formatted(terminal, merchant, store, created, created));
            stmt.execute(("""
                INSERT INTO pos_terminal_enrollment_challenges
                  (id, merchant_id, store_id, terminal_id, issued_by_user_id,
                   nonce_sha256, issued_at, expires_at, consumed_at,
                   verified_key_fingerprint_sha256)
                VALUES ('%s','%s','%s','%s','%s','%s','%s','%s','%s','%s')
                """).formatted(challenge, merchant, store, terminal, user,
                    "b".repeat(64), created, expires, created, "a".repeat(64)));
            stmt.execute(("""
                INSERT INTO pos_terminal_trusted_device_keys
                  (id, merchant_id, store_id, terminal_id, public_key_spki_base64,
                   key_fingerprint_sha256, attestation_issuer, attestation_evidence_sha256,
                   approved_by_user_id, attested_at, expires_at, created_at)
                VALUES ('%s','%s','%s','%s','TEST_SPKI','%s','TEST_ISSUER','%s',
                        '%s','%s','%s','%s')
                """).formatted(key, merchant, store, terminal,
                    "a".repeat(64), "c".repeat(64), user, created, expires, created));
            var activation = ("""
                INSERT INTO pos_terminal_activation_records
                  (id, merchant_id, store_id, terminal_id, challenge_id, trusted_key_id,
                   activated_by_user_id, provider_issuer, provider_receipt_sha256,
                   credential_expires_at, activated_at)
                VALUES ('%s','%s','%s','%s','%s','%s','%s','TEST_PROVIDER','%s','%s','%s')
                """);
            stmt.execute(activation.formatted(UUID.randomUUID(), merchant, store, terminal,
                challenge, key, user, "d".repeat(64), expires, created));

            // A terminal can have only one activation record, even with a fresh ID.
            SQLException duplicate = assertThrows(SQLException.class, () ->
                stmt.execute(activation.formatted(UUID.randomUUID(), merchant, store, terminal,
                    challenge, key, user, "d".repeat(64), expires, created)));
            assertEquals("23505", duplicate.getSQLState());

            // Use a NEW challenge here, otherwise the UNIQUE challenge guard
            // rejects first and we never exercise the composite tenant FK.
            UUID anotherChallenge = UUID.randomUUID();
            stmt.execute(("""
                INSERT INTO pos_terminal_enrollment_challenges
                  (id, merchant_id, store_id, terminal_id, issued_by_user_id,
                   nonce_sha256, issued_at, expires_at, consumed_at,
                   verified_key_fingerprint_sha256)
                VALUES ('%s','%s','%s','%s','%s','%s','%s','%s','%s','%s')
                """).formatted(anotherChallenge, merchant, store, terminal, user,
                    "b".repeat(64), created, expires, created, "a".repeat(64)));

            // Tenant-scope references cannot be mixed and matched.
            SQLException wrongScope = assertThrows(SQLException.class, () ->
                stmt.execute(activation.formatted(UUID.randomUUID(), wrongMerchant, store,
                    terminal, anotherChallenge, key, user, "d".repeat(64), expires, created)));
            assertEquals("23503", wrongScope.getSQLState());

            SQLException badProofHash = assertThrows(SQLException.class, () ->
                stmt.execute(("UPDATE pos_terminal_enrollment_challenges " +
                    "SET verified_key_fingerprint_sha256='bad' WHERE id='%s'")
                    .formatted(challenge)));
            assertEquals("23514", badProofHash.getSQLState());
        }
    }

}
