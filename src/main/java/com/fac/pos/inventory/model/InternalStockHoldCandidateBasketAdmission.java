package com.fac.pos.inventory.model;

import com.fac.pos.inventory.model.StockMovementArithmetic.Scope;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;

/**
 * Dormant PostgreSQL proof that a proposed multi-line basket is held as one
 * all-or-nothing transaction, with a durable, exact-input denial replay.
 *
 * NO Spring bean or HTTP endpoint. All input stock is hypothetical,
 * SIMULATION_ONLY_UNVERIFIED, not a provider/merchant-approved inventory.
 * No payment, quote, fiscal, timeout-based release or financial side effects.
 *
 * Lock acquisition is sorted by product/unit UUID before every V56 balance
 * UPDATE. Caller input order cannot create an A->B versus B->A row deadlock.
 * All backend instances must share the same PostgreSQL database.
 */
public final class InternalStockHoldCandidateBasketAdmission {
    public static final int MAX_LINES = 16;
    private static final long MAX_ATOMS = StockMovementArithmetic.MAX_ATOMS;
    private static final Comparator<Line> ORDER =
        Comparator.comparing((Line line) -> line.scope().productId())
            .thenComparing(line -> line.scope().unitId());

    private final DataSource dataSource;

    public InternalStockHoldCandidateBasketAdmission(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "Candidate DataSource required");
    }

    public enum Outcome { HELD, INSUFFICIENT }

    /** Identity and unit atom count only; NEVER a sellable price/stock line. */
    public record Line(UUID holdId, Scope scope, long atoms) {
        public Line {
            Objects.requireNonNull(holdId, "Candidate hold ID required");
            Objects.requireNonNull(scope, "Candidate scoped item required");
            if (atoms < 1 || atoms > MAX_ATOMS) {
                throw new IllegalArgumentException("Invalid candidate line quantity");
            }
        }
    }

    /** Durable whole-basket outcome, not a payment or posted sale. */
    public record Receipt(UUID requestId, UUID batchId, List<Line> lines,
            Outcome outcome) {
        public Receipt {
            Objects.requireNonNull(requestId);
            Objects.requireNonNull(batchId);
            Objects.requireNonNull(lines);
            Objects.requireNonNull(outcome);
            lines = List.copyOf(lines);
        }
    }

    private record StoredLine(Line line, UUID admissionRequestId) {}

    /**
     * Rejects mixed stores, duplicate product/unit scopes and repeated hold
     * IDs before touching the database. Each identity appears once per basket.
     *
     * A successful request uses the SAME JDBC connection and transaction to:
     * persist immutable input, acquire V56 balance locks in canonical order,
     * create V56 final HELD receipts plus V57 hold states, and finalize V58.
     * If any line is insufficient, a SAVEPOINT rolls back ALL line receipts,
     * holds and balance updates but commits an immutable INSUFFICIENT batch
     * response for safe duplicate replay even after restocking.
     *
     * If a request key collides, compare its persisted complete line list.
     * A changed request or a different request reusing batchId fails closed.
     * No automatic retry or recovery of payment UNKNOWN is performed.
     */
    public Receipt place(UUID requestId, UUID batchId, List<Line> requestedLines) {
        Objects.requireNonNull(requestId, "Candidate basket request ID required");
        Objects.requireNonNull(batchId, "Candidate basket ID required");
        List<Line> lines = normalizedLines(requestedLines);
        Scope firstScope = lines.getFirst().scope();
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Receipt receipt;
                if (insertPendingBatch(connection, requestId, batchId, firstScope, lines.size())) {
                    List<StoredLine> stored = persistBatchLines(connection, batchId, lines);
                    Savepoint beforeStock = connection.setSavepoint();
                    boolean accepted = reserveAll(connection, stored);
                    if (!accepted) {
                        // The initial PENDING header and exact immutable input
                        // survive; every synthetic hold/stock debit is undone.
                        connection.rollback(beforeStock);
                    }
                    Outcome outcome = accepted ? Outcome.HELD : Outcome.INSUFFICIENT;
                    finalizeBatch(connection, requestId, outcome);
                    receipt = new Receipt(requestId, batchId, lines, outcome);
                } else {
                    receipt = readExisting(connection, requestId);
                    if (!receipt.batchId().equals(batchId)
                            || !receipt.lines().equals(lines)) {
                        throw new IllegalArgumentException(
                            "Candidate basket request ID reused with different input");
                    }
                }
                connection.commit();
                return receipt;
            } catch (SQLException | RuntimeException exception) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    exception.addSuppressed(rollbackFailure);
                }
                if (exception instanceof SQLException sql) {
                    throw new IllegalStateException(
                        "Candidate atomic basket transaction failed", sql);
                }
                throw exception;
            }
        } catch (SQLException unavailable) {
            throw new IllegalStateException(
                "Candidate basket PostgreSQL unavailable", unavailable);
        }
    }

    private static List<Line> normalizedLines(List<Line> requested) {
        Objects.requireNonNull(requested, "Candidate basket lines required");
        if (requested.isEmpty() || requested.size() > MAX_LINES) {
            throw new IllegalArgumentException("Candidate basket line count outside 1..16");
        }
        var lines = new ArrayList<Line>(requested.size());
        Set<Scope> scopes = new HashSet<>();
        Set<UUID> holds = new HashSet<>();
        Scope first = null;
        for (Line line : requested) {
            Objects.requireNonNull(line, "Candidate basket line is null");
            if (first == null) first = line.scope();
            if (!first.merchantId().equals(line.scope().merchantId())
                    || !first.storeId().equals(line.scope().storeId())) {
                throw new IllegalArgumentException("Cross-store candidate basket not allowed");
            }
            if (!scopes.add(line.scope())) {
                throw new IllegalArgumentException("Aggregate duplicate candidate product/unit");
            }
            if (!holds.add(line.holdId())) {
                throw new IllegalArgumentException("Repeated candidate hold ID");
            }
            lines.add(line);
        }
        lines.sort(ORDER);
        return List.copyOf(lines);
    }

    private static boolean insertPendingBatch(Connection connection,
            UUID request, UUID batch, Scope scope, int count) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO pos_internal_stock_hold_candidate_batches
                    (request_id, batch_id, merchant_id, store_id, line_count)
                VALUES (?, ?, ?, ?, ?)
                -- Both requestId and batchId are unique; PostgreSQL may
                -- arbitrate either index first for simultaneous duplicates.
                ON CONFLICT DO NOTHING
                RETURNING request_id
                """)) {
            statement.setObject(1, request);
            statement.setObject(2, batch);
            statement.setObject(3, scope.merchantId());
            statement.setObject(4, scope.storeId());
            statement.setInt(5, count);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private static List<StoredLine> persistBatchLines(Connection connection,
            UUID batchId, List<Line> lines) throws SQLException {
        var stored = new ArrayList<StoredLine>(lines.size());
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO pos_internal_stock_hold_candidate_batch_lines
                    (batch_id, line_number, merchant_id, store_id, product_id,
                     unit_id, hold_id, admission_request_id, requested_atoms)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)) {
            int number = 0;
            for (Line line : lines) {
                UUID admissionRequest = UUID.randomUUID();
                statement.setObject(1, batchId);
                statement.setInt(2, ++number);
                bindScope(statement, 3, line.scope());
                statement.setObject(7, line.holdId());
                statement.setObject(8, admissionRequest);
                statement.setLong(9, line.atoms());
                if (statement.executeUpdate() != 1) {
                    throw new IllegalStateException("Candidate batch line not persisted");
                }
                stored.add(new StoredLine(line, admissionRequest));
            }
        }
        return List.copyOf(stored);
    }

    private static boolean reserveAll(Connection connection,
            List<StoredLine> storedLines) throws SQLException {
        // The line list is already sorted by productId then unitId; never
        // change that order when adding stock locks or a provider adapter.
        for (StoredLine stored : storedLines) {
            Line line = stored.line();
            // A V56 receipt has a composite FK to the candidate balance.
            // An ABSENT scoped balance must yield a persisted whole-basket
            // denial, not a FK exception before the guarded UPDATE runs.
            // This checks only ROW EXISTENCE, never available quantity:
            // the conditional UPDATE below remains the concurrency gate.
            if (!scopedBalanceExists(connection, line.scope())) {
                return false;
            }
            if (!insertAdmissionPending(connection,
                    stored.admissionRequestId(), line)) {
                // A hold ID collides with another request. Never silently
                // adopt it or decrement stock as a second holder.
                throw new IllegalArgumentException(
                    "Candidate basket hold ID already used");
            }
            if (!reserveOne(connection, line.scope(), line.atoms())) {
                return false;
            }
            finalizeAdmission(connection, stored.admissionRequestId());
        }
        return true;
    }

    private static boolean scopedBalanceExists(Connection connection,
            Scope scope) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT 1 FROM pos_internal_stock_hold_candidate_balances
                WHERE merchant_id = ? AND store_id = ?
                  AND product_id = ? AND unit_id = ?
                """)) {
            bindScope(statement, 1, scope);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return false;
                if (result.next()) {
                    throw new IllegalStateException("Nonunique candidate balance scope");
                }
                return true;
            }
        }
    }

    private static boolean insertAdmissionPending(Connection connection,
            UUID admissionRequestId, Line line) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO pos_internal_stock_hold_candidate_receipts
                    (request_id, hold_id, merchant_id, store_id, product_id,
                     unit_id, requested_atoms, outcome, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', CURRENT_TIMESTAMP)
                ON CONFLICT DO NOTHING
                RETURNING request_id
                """)) {
            statement.setObject(1, admissionRequestId);
            statement.setObject(2, line.holdId());
            bindScope(statement, 3, line.scope());
            statement.setLong(7, line.atoms());
            try (ResultSet inserted = statement.executeQuery()) {
                return inserted.next();
            }
        }
    }

    private static boolean reserveOne(Connection connection, Scope scope,
            long atoms) throws SQLException {
        // PostgreSQL READ COMMITTED rechecks the quantity guard after
        // waiting for another row locker, preventing final-unit oversell.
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
                    throw new IllegalStateException("Nonunique candidate balance scope");
                }
                return true;
            }
        }
    }

    private static void finalizeAdmission(Connection connection, UUID request)
            throws SQLException {
        // V57 trigger opens one hold state in this transaction. If it fails,
        // the entire basket (not just this one line) is rolled back.
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE pos_internal_stock_hold_candidate_receipts
                SET outcome = 'HELD'
                WHERE request_id = ? AND outcome = 'PENDING'
                """)) {
            statement.setObject(1, request);
            if (statement.executeUpdate() != 1) {
                throw new IllegalStateException("Candidate basket line not finalizable");
            }
        }
    }

    private static void finalizeBatch(Connection connection, UUID request,
            Outcome outcome) throws SQLException {
        // V58 trigger checks exact immutable line count and that ALL V56
        // HELD receipts (or NONE when denied) match the persisted input.
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE pos_internal_stock_hold_candidate_batches
                SET outcome = ? WHERE request_id = ? AND outcome = 'PENDING'
                """)) {
            statement.setString(1, outcome.name());
            statement.setObject(2, request);
            if (statement.executeUpdate() != 1) {
                throw new IllegalStateException("Candidate basket not finalizable");
            }
        }
    }

    private static Receipt readExisting(Connection connection, UUID requestId)
            throws SQLException {
        UUID batchId;
        UUID merchant;
        UUID store;
        int count;
        Outcome outcome;
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT batch_id, merchant_id, store_id, line_count, outcome
                FROM pos_internal_stock_hold_candidate_batches
                WHERE request_id = ?
                """)) {
            statement.setObject(1, requestId);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    // A different requestId reused this batchId and won
                    // the other unique index. No receipt belongs to us.
                    throw new IllegalArgumentException(
                        "Candidate basket ID used by another request");
                }
                batchId = row.getObject("batch_id", UUID.class);
                merchant = row.getObject("merchant_id", UUID.class);
                store = row.getObject("store_id", UUID.class);
                count = row.getInt("line_count");
                String status = row.getString("outcome");
                if ("PENDING".equals(status) || row.next()) {
                    throw new IllegalStateException("Candidate batch not final");
                }
                outcome = Outcome.valueOf(status);
            }
        }
        var lines = new ArrayList<Line>(count);
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT hold_id, merchant_id, store_id, product_id, unit_id,
                       requested_atoms
                FROM pos_internal_stock_hold_candidate_batch_lines
                WHERE batch_id = ?
                ORDER BY line_number
                """)) {
            statement.setObject(1, batchId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    if (!merchant.equals(rows.getObject("merchant_id", UUID.class))
                            || !store.equals(rows.getObject("store_id", UUID.class))) {
                        throw new IllegalStateException(
                            "Candidate stored basket scope mismatch");
                    }
                    lines.add(new Line(
                        rows.getObject("hold_id", UUID.class),
                        new Scope(merchant, store,
                            rows.getObject("product_id", UUID.class),
                            rows.getObject("unit_id", UUID.class)),
                        rows.getLong("requested_atoms")));
                }
            }
        }
        if (lines.size() != count || count < 1 || count > MAX_LINES) {
            throw new IllegalStateException("Candidate basket stored line count mismatch");
        }
        return new Receipt(requestId, batchId, List.copyOf(lines), outcome);
    }

    private static void bindScope(PreparedStatement statement, int first,
            Scope scope) throws SQLException {
        statement.setObject(first, scope.merchantId());
        statement.setObject(first + 1, scope.storeId());
        statement.setObject(first + 2, scope.productId());
        statement.setObject(first + 3, scope.unitId());
    }
}
