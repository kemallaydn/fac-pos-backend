package com.fac.pos.inventory.model;

import com.fac.pos.inventory.model.StockMovementArithmetic.Scope;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;

/**
 * Dormant PostgreSQL **candidate concurrency proof**, NOT live stock.
 *
 * Intentionally not a Spring bean and not called by any controller, quote,
 * checkout or payment service. Existing stock proposal records and units are
 * UNVERIFIED. A legitimate merchant-approved opening balance, principal
 * authorization, unit conversion, hold expiry, fulfilment and fiscal/payment
 * evidence must be designed independently before real inventory activation.
 *
 * The database (not Java synchronized / Redis) is the serialization point.
 * Every independent backend instance must use the same PostgreSQL database.
 */
public final class InternalStockHoldCandidateAdmission {
    private static final long MAX_ATOMS = StockMovementArithmetic.MAX_ATOMS;
    private final DataSource dataSource;

    public InternalStockHoldCandidateAdmission(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource);
    }

    public enum Outcome { HELD, INSUFFICIENT }

    public record Receipt(UUID requestId, UUID holdId, Scope scope,
            long requestedAtoms, Outcome outcome) {
        public Receipt {
            Objects.requireNonNull(requestId);
            Objects.requireNonNull(holdId);
            Objects.requireNonNull(scope);
            Objects.requireNonNull(outcome);
            if (requestedAtoms <= 0 || requestedAtoms > MAX_ATOMS) {
                throw new IllegalArgumentException("Invalid candidate quantity");
            }
        }
    }

    /**
     * Places exactly one hypothetical hold. A repeated identical requestId
     * returns its original immutable result after the first transaction has
     * committed. The same requestId with different hold/scope/quantity fails
     * closed. Denied requests are durably fenced too, even after balance
     * changes, to avoid unsafe delayed network retries.
     *
     * This method owns a single JDBC transaction and commits both the unique
     * request receipt and the balance update, or rolls back both on errors.
     */
    public Receipt place(UUID requestId, UUID holdId, Scope scope, long atoms) {
        Objects.requireNonNull(requestId, "Candidate requestId required");
        Objects.requireNonNull(holdId, "Candidate holdId required");
        Objects.requireNonNull(scope, "Candidate stock scope required");
        if (atoms <= 0 || atoms > MAX_ATOMS) {
            throw new IllegalArgumentException("Invalid candidate hold quantity");
        }
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Receipt result;
                if (insertPending(connection, requestId, holdId, scope, atoms)) {
                    var outcome = reserveExactlyOnce(connection, scope, atoms)
                        ? Outcome.HELD : Outcome.INSUFFICIENT;
                    finalizeReceipt(connection, requestId, outcome);
                    result = new Receipt(requestId, holdId, scope, atoms, outcome);
                } else {
                    result = readOriginal(connection, requestId);
                    if (!result.holdId().equals(holdId) ||
                            !result.scope().equals(scope) ||
                            result.requestedAtoms() != atoms) {
                        throw new IllegalArgumentException(
                            "Candidate idempotency key reused for different input");
                    }
                }
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException problem) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailed) {
                    problem.addSuppressed(rollbackFailed);
                }
                if (problem instanceof SQLException sql) {
                    throw new IllegalStateException(
                        "Candidate PostgreSQL hold admission failed", sql);
                }
                throw problem;
            }
        } catch (SQLException connectionFailure) {
            throw new IllegalStateException(
                "Candidate PostgreSQL transaction unavailable", connectionFailure);
        }
    }

    private static boolean insertPending(Connection connection, UUID requestId,
            UUID holdId, Scope scope, long atoms) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO pos_internal_stock_hold_candidate_receipts
                    (request_id, hold_id, merchant_id, store_id, product_id,
                     unit_id, requested_atoms, outcome, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', CURRENT_TIMESTAMP)
                -- Both request_id and hold_id are unique. Concurrent
                -- identical retries may encounter either constraint first;
                -- handle all uniqueness conflicts by reading/validating the
                -- original request_id receipt, never by reserving twice.
                ON CONFLICT DO NOTHING
                RETURNING request_id
                """)) {
            statement.setObject(1, requestId);
            statement.setObject(2, holdId);
            bindScope(statement, 3, scope);
            statement.setLong(7, atoms);
            try (ResultSet inserted = statement.executeQuery()) {
                return inserted.next();
            }
        }
    }

    private static boolean reserveExactlyOnce(Connection connection, Scope scope,
            long atoms) throws SQLException {
        // PostgreSQL UPDATE holds a row lock. At READ COMMITTED a concurrent
        // UPDATE rechecks this WHERE clause after waiting for the other writer:
        // with one remaining atom at most ONE contender can increment reserved.
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE pos_internal_stock_hold_candidate_balances
                SET reserved_atoms = reserved_atoms + ?,
                    version = version + 1
                WHERE merchant_id = ? AND store_id = ?
                  AND product_id = ? AND unit_id = ?
                  AND on_hand_atoms - reserved_atoms >= ?
                  AND version < 1000000000000
                RETURNING reserved_atoms
                """)) {
            statement.setLong(1, atoms);
            bindScope(statement, 2, scope);
            statement.setLong(6, atoms);
            try (ResultSet updated = statement.executeQuery()) {
                if (!updated.next()) return false;
                if (updated.next()) {
                    throw new IllegalStateException("Candidate stock scope not unique");
                }
                return true;
            }
        }
    }

    private static void finalizeReceipt(Connection connection, UUID requestId,
            Outcome outcome) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE pos_internal_stock_hold_candidate_receipts
                SET outcome = ? WHERE request_id = ? AND outcome = 'PENDING'
                """)) {
            statement.setString(1, outcome.name());
            statement.setObject(2, requestId);
            if (statement.executeUpdate() != 1) {
                throw new IllegalStateException("Candidate hold receipt was not finalizable");
            }
        }
    }

    private static Receipt readOriginal(Connection connection, UUID requestId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT hold_id, merchant_id, store_id, product_id, unit_id,
                       requested_atoms, outcome
                FROM pos_internal_stock_hold_candidate_receipts
                WHERE request_id = ?
                """)) {
            statement.setObject(1, requestId);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    throw new IllegalStateException("Candidate replay receipt missing");
                }
                var scope = new Scope(
                    row.getObject("merchant_id", UUID.class),
                    row.getObject("store_id", UUID.class),
                    row.getObject("product_id", UUID.class),
                    row.getObject("unit_id", UUID.class));
                var result = new Receipt(requestId,
                    row.getObject("hold_id", UUID.class), scope,
                    row.getLong("requested_atoms"),
                    Outcome.valueOf(row.getString("outcome")));
                if (row.next()) {
                    throw new IllegalStateException("Multiple candidate receipts per request");
                }
                return result;
            }
        }
    }

    private static void bindScope(PreparedStatement statement, int start,
            Scope scope) throws SQLException {
        statement.setObject(start, scope.merchantId());
        statement.setObject(start + 1, scope.storeId());
        statement.setObject(start + 2, scope.productId());
        statement.setObject(start + 3, scope.unitId());
    }
}
