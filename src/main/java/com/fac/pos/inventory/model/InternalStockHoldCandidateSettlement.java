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
 * Pure PostgreSQL candidate hold RELEASE/FULFILL concurrency proof.
 *
 * NOT a Spring bean or live checkout operation; no API, payment result,
 * actor authorization, approved unit, trusted opening stock or TTL.
 * Callers in production are intentionally absent. A provider UNKNOWN result
 * MUST NOT automatically call RELEASE, nor should this class be wired into
 * financial flows without separately approved provider reconciliation.
 */
public final class InternalStockHoldCandidateSettlement {
    private static final long LIMIT = StockMovementArithmetic.MAX_ATOMS;
    private final DataSource dataSource;

    public InternalStockHoldCandidateSettlement(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "DataSource required");
    }

    public enum Action { RELEASE, FULFILL }

    /** Durable immutable idempotency result; not a financial confirmation. */
    public record Applied(UUID requestId, UUID holdId, Scope scope, Action action,
            long quantityAtoms, long expectedHoldVersion, long resultHoldVersion) {
        public Applied {
            Objects.requireNonNull(requestId);
            Objects.requireNonNull(holdId);
            Objects.requireNonNull(scope);
            Objects.requireNonNull(action);
            if (quantityAtoms < 1 || quantityAtoms > LIMIT
                    || expectedHoldVersion < 0 || expectedHoldVersion >= LIMIT
                    || resultHoldVersion != expectedHoldVersion + 1) {
                throw new IllegalArgumentException("Invalid proposed settlement receipt");
            }
        }
    }

    /**
     * One transaction locks the exact hold via a conditional UPDATE, then
     * atomically adjusts the same scoped aggregate reserved/on-hand balance
     * and finalizes the unique event. A failed validation, over-consumption,
     * bad expectedHoldVersion or foreign scope rolls the ENTIRE transaction
     * back (including the transient idempotency receipt).
     *
     * Identical successful requestId retries return their original result.
     * A replay with changed hold, action, atoms, expectedVersion or scope
     * never replays a different operation. No automatic retry is performed.
     */
    public Applied apply(UUID requestId, UUID holdId, Scope scope,
            long expectedHoldVersion, Action action, long quantityAtoms) {
        Objects.requireNonNull(requestId, "Candidate requestId required");
        Objects.requireNonNull(holdId, "Candidate holdId required");
        Objects.requireNonNull(scope, "Candidate scope required");
        Objects.requireNonNull(action, "Candidate action required");
        if (quantityAtoms < 1 || quantityAtoms > LIMIT
                || expectedHoldVersion < 0 || expectedHoldVersion >= LIMIT) {
            throw new IllegalArgumentException("Invalid candidate settlement input");
        }
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Applied result;
                if (insertPending(connection, requestId, holdId, action,
                        quantityAtoms, expectedHoldVersion)) {
                    long nextVersion = updateHold(
                        connection, holdId, scope, expectedHoldVersion, action, quantityAtoms);
                    updateBalance(connection, scope, action, quantityAtoms);
                    finalizeEvent(connection, requestId, nextVersion);
                    result = new Applied(requestId, holdId, scope,
                        action, quantityAtoms, expectedHoldVersion, nextVersion);
                } else {
                    result = readOriginal(connection, requestId);
                    if (!result.holdId().equals(holdId)
                            || !result.scope().equals(scope)
                            || result.action() != action
                            || result.quantityAtoms() != quantityAtoms
                            || result.expectedHoldVersion() != expectedHoldVersion) {
                        throw new IllegalArgumentException(
                            "Candidate settlement request ID reused with different input");
                    }
                }
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException cause) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    cause.addSuppressed(rollbackFailure);
                }
                if (cause instanceof SQLException sql) {
                    throw new IllegalStateException("Candidate settlement transaction failed", sql);
                }
                throw cause;
            }
        } catch (SQLException failure) {
            throw new IllegalStateException("Candidate settlement database unavailable", failure);
        }
    }

    private static boolean insertPending(Connection connection, UUID requestId,
            UUID holdId, Action action, long atoms, long expectedVersion) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO pos_internal_stock_hold_candidate_settlements
                  (request_id, hold_id, action, requested_atoms, expected_hold_version)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (request_id) DO NOTHING
                RETURNING request_id
                """)) {
            statement.setObject(1, requestId);
            statement.setObject(2, holdId);
            statement.setString(3, action.name());
            statement.setLong(4, atoms);
            statement.setLong(5, expectedVersion);
            try (ResultSet inserted = statement.executeQuery()) {
                return inserted.next();
            }
        }
    }

    private static long updateHold(Connection connection, UUID holdId, Scope scope,
            long version, Action action, long atoms) throws SQLException {
        // This UPDATE locks the hold row: even two distinct request IDs
        // contending to RELEASE vs FULFILL the final atom cannot both win.
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE pos_internal_stock_hold_candidate_states h
                SET remaining_atoms = remaining_atoms - ?,
                    released_atoms = released_atoms +
                        CASE WHEN ? = 'RELEASE' THEN ? ELSE 0 END,
                    fulfilled_atoms = fulfilled_atoms +
                        CASE WHEN ? = 'FULFILL' THEN ? ELSE 0 END,
                    hold_version = hold_version + 1
                WHERE h.hold_id = ?
                  AND h.remaining_atoms >= ?
                  AND h.hold_version = ?
                  AND h.hold_version < 1000000000000
                  AND EXISTS (
                    SELECT 1 FROM pos_internal_stock_hold_candidate_receipts r
                    WHERE r.hold_id = h.hold_id AND r.outcome = 'HELD'
                      AND r.merchant_id = ? AND r.store_id = ?
                      AND r.product_id = ? AND r.unit_id = ?
                  )
                RETURNING h.hold_version
                """)) {
            statement.setLong(1, atoms);
            statement.setString(2, action.name());
            statement.setLong(3, atoms);
            statement.setString(4, action.name());
            statement.setLong(5, atoms);
            statement.setObject(6, holdId);
            statement.setLong(7, atoms);
            statement.setLong(8, version);
            bindScope(statement, 9, scope);
            try (ResultSet updated = statement.executeQuery()) {
                if (!updated.next()) {
                    throw new IllegalArgumentException(
                        "Unknown, foreign, exhausted or stale candidate hold");
                }
                long newVersion = updated.getLong(1);
                if (updated.next()) {
                    throw new IllegalStateException("Nonunique candidate hold");
                }
                return newVersion;
            }
        }
    }

    private static void updateBalance(Connection connection, Scope scope,
            Action action, long atoms) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE pos_internal_stock_hold_candidate_balances
                SET reserved_atoms = reserved_atoms - ?,
                    on_hand_atoms = on_hand_atoms -
                      CASE WHEN ? = 'FULFILL' THEN ? ELSE 0 END,
                    version = version + 1
                WHERE merchant_id = ? AND store_id = ?
                  AND product_id = ? AND unit_id = ?
                  AND reserved_atoms >= ?
                  AND on_hand_atoms >= ?
                  AND version < 1000000000000
                RETURNING reserved_atoms
                """)) {
            statement.setLong(1, atoms);
            statement.setString(2, action.name());
            statement.setLong(3, atoms);
            bindScope(statement, 4, scope);
            statement.setLong(8, atoms);
            statement.setLong(9, atoms);
            try (ResultSet updated = statement.executeQuery()) {
                if (!updated.next() || updated.next()) {
                    throw new IllegalStateException(
                        "Candidate aggregate stock accounting mismatch");
                }
            }
        }
    }

    private static void finalizeEvent(Connection connection, UUID requestId,
            long nextVersion) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE pos_internal_stock_hold_candidate_settlements
                SET outcome = 'APPLIED', result_hold_version = ?
                WHERE request_id = ? AND outcome = 'PENDING'
                """)) {
            statement.setLong(1, nextVersion);
            statement.setObject(2, requestId);
            if (statement.executeUpdate() != 1) {
                throw new IllegalStateException("Candidate settlement receipt not finalizable");
            }
        }
    }

    private static Applied readOriginal(Connection connection, UUID requestId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT s.hold_id, s.action, s.requested_atoms,
                  s.expected_hold_version, s.result_hold_version, s.outcome,
                  r.merchant_id, r.store_id, r.product_id, r.unit_id
                FROM pos_internal_stock_hold_candidate_settlements s
                  JOIN pos_internal_stock_hold_candidate_receipts r
                    ON r.hold_id = s.hold_id
                WHERE s.request_id = ?
                """)) {
            statement.setObject(1, requestId);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next() || !"APPLIED".equals(row.getString("outcome"))) {
                    throw new IllegalStateException("Final candidate settlement receipt missing");
                }
                Scope scope = new Scope(
                    row.getObject("merchant_id", UUID.class),
                    row.getObject("store_id", UUID.class),
                    row.getObject("product_id", UUID.class),
                    row.getObject("unit_id", UUID.class));
                Applied existing = new Applied(requestId,
                    row.getObject("hold_id", UUID.class), scope,
                    Action.valueOf(row.getString("action")),
                    row.getLong("requested_atoms"),
                    row.getLong("expected_hold_version"),
                    row.getLong("result_hold_version"));
                if (row.next()) {
                    throw new IllegalStateException("Nonunique candidate settlement event");
                }
                return existing;
            }
        }
    }

    private static void bindScope(PreparedStatement statement, int first,
            Scope scope) throws SQLException {
        statement.setObject(first, scope.merchantId());
        statement.setObject(first + 1, scope.storeId());
        statement.setObject(first + 2, scope.productId());
        statement.setObject(first + 3, scope.unitId());
    }
}
