package com.fac.pos.inventory.model;

import com.fac.pos.inventory.model.StockMovementArithmetic.Scope;
import com.fac.pos.inventory.model.InternalStockHoldCandidateSettlement.Action;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;

/**
 * Dormant PostgreSQL-only candidate: settle ALL untouched V58 basket holds
 * in one transaction. NEVER call from payment UNKNOWN, TTL, real checkout,
 * a production Spring bean or an HTTP endpoint. Simulation-only stock.
 */
public final class InternalStockHoldCandidateBasketSettlement {
    private final DataSource dataSource;

    public InternalStockHoldCandidateBasketSettlement(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource);
    }

    public record Settled(UUID requestId, UUID batchId, UUID merchantId, UUID storeId,
            int lineCount, Action action) {
        public Settled {
            Objects.requireNonNull(requestId);
            Objects.requireNonNull(batchId);
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(storeId);
            Objects.requireNonNull(action);
            if (lineCount < 1 || lineCount > 16) {
                throw new IllegalArgumentException("Invalid candidate settlement count");
            }
        }
    }

    private record Line(int number, UUID holdId, Scope scope, long atoms) {}

    /**
     * Only explicit, exact merchant/store scoped RELEASE or FULFILL is modeled.
     * No payment status is accepted and the scope is not actor authorization.
     * All holds must still be complete/unsettled at version zero. A prior
     * partial RELEASE/FULFILL, stale scope or racing settlement rejects
     * the whole transaction, preserving all quantities and receipts.
     */
    public Settled settle(UUID requestId, UUID batchId, UUID merchantId, UUID storeId, Action action) {
        Objects.requireNonNull(requestId, "Candidate settlement request required");
        Objects.requireNonNull(batchId, "Candidate basket required");
        Objects.requireNonNull(merchantId, "Candidate merchant required");
        Objects.requireNonNull(storeId, "Candidate store required");
        Objects.requireNonNull(action, "Candidate settlement action required");
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Settled result;
                // Explicit caller scope must match the immutable V58 parent before
                // inserting even a PENDING settlement receipt or replaying one.
                List<Line> lines = readOriginalLines(connection, batchId, merchantId, storeId);
                if (insertPending(connection, requestId, batchId, lines.size(), action)) {
                    for (Line line : lines) {
                        // One new event per line, with all writes in the SAME transaction.
                        UUID event = UUID.randomUUID();
                        insertSettlement(connection, event, line, action);
                        updateHold(connection, line, action);
                        updateBalance(connection, line, action);
                        finalizeSettlement(connection, event);
                        insertSettledLine(connection, requestId, event, line);
                    }
                    finalizeBatch(connection, requestId, action);
                    result = new Settled(requestId, batchId, merchantId, storeId, lines.size(), action);
                } else {
                    result = readExisting(connection, requestId);
                    if (!result.batchId().equals(batchId)
                            || !result.merchantId().equals(merchantId)
                            || !result.storeId().equals(storeId)
                            || result.lineCount() != lines.size()
                            || result.action() != action) {
                        throw new IllegalArgumentException("Candidate request ID reused");
                    }
                }
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException failure) {
                try { connection.rollback(); }
                catch (SQLException rollback) { failure.addSuppressed(rollback); }
                if (failure instanceof SQLException sql) {
                    throw new IllegalStateException("Candidate basket settlement database failure", sql);
                }
                throw failure;
            }
        } catch (SQLException failure) {
            throw new IllegalStateException("Candidate PostgreSQL connection unavailable", failure);
        }
    }

    private static boolean insertPending(Connection connection, UUID requestId, UUID batchId, int count, Action action)
            throws SQLException {
        try (var sql = connection.prepareStatement("""
            INSERT INTO pos_internal_stock_hold_candidate_batch_releases
              (request_id,batch_id,line_count,action)
            VALUES (?,?,?,?)
            ON CONFLICT DO NOTHING RETURNING request_id
            """)) {
            sql.setObject(1, requestId);
            sql.setObject(2, batchId);
            sql.setInt(3, count);
            sql.setString(4, action.name());
            try (ResultSet row = sql.executeQuery()) { return row.next(); }
        }
    }

    private static List<Line> readOriginalLines(Connection connection, UUID batchId,
            UUID merchantId, UUID storeId) throws SQLException {
        try (var sql = connection.prepareStatement("""
            SELECT b.line_count, l.line_number,l.hold_id,l.merchant_id,
                   l.store_id,l.product_id,l.unit_id,l.requested_atoms
            FROM pos_internal_stock_hold_candidate_batches b
            JOIN pos_internal_stock_hold_candidate_batch_lines l ON l.batch_id=b.batch_id
            WHERE b.batch_id=? AND b.merchant_id=? AND b.store_id=?
              AND b.outcome='HELD'
            ORDER BY l.line_number
            """)) {
            sql.setObject(1, batchId);
            sql.setObject(2, merchantId);
            sql.setObject(3, storeId);
            List<Line> lines = new ArrayList<>();
            int count = -1;
            try (ResultSet rows = sql.executeQuery()) {
                while (rows.next()) {
                    if (count == -1) count = rows.getInt("line_count");
                    if (count != rows.getInt("line_count")
                            || rows.getInt("line_number") != lines.size() + 1
                            || !merchantId.equals(rows.getObject("merchant_id", UUID.class))
                            || !storeId.equals(rows.getObject("store_id", UUID.class))) {
                        throw new IllegalStateException("Candidate basket sequence mismatch");
                    }
                    lines.add(new Line(rows.getInt("line_number"),
                        rows.getObject("hold_id", UUID.class),
                        new Scope(rows.getObject("merchant_id", UUID.class),
                            rows.getObject("store_id", UUID.class),
                            rows.getObject("product_id", UUID.class),
                            rows.getObject("unit_id", UUID.class)),
                        rows.getLong("requested_atoms")));
                }
            }
            if (lines.size() != count || count < 1 || count > 16) {
                throw new IllegalArgumentException("Unknown or incomplete HELD candidate basket");
            }
            return List.copyOf(lines);
        }
    }

    private static void insertSettlement(Connection c, UUID event, Line line, Action action)
            throws SQLException {
        try (var q=c.prepareStatement("""
            INSERT INTO pos_internal_stock_hold_candidate_settlements
              (request_id,hold_id,action,requested_atoms,expected_hold_version)
            VALUES (?,?,?,?,0)
            """)) {
            q.setObject(1,event); q.setObject(2,line.holdId());
            q.setString(3,action.name()); q.setLong(4,line.atoms());
            if(q.executeUpdate()!=1) throw new IllegalStateException("Missing settlement event");
        }
    }

    private static void updateHold(Connection c, Line line, Action action) throws SQLException {
        try (var q=c.prepareStatement("""
            UPDATE pos_internal_stock_hold_candidate_states h
            SET remaining_atoms=0, released_atoms=?, fulfilled_atoms=?, hold_version=1
            WHERE h.hold_id=? AND h.hold_version=0
              AND h.original_atoms=? AND h.remaining_atoms=?
              AND h.released_atoms=0 AND h.fulfilled_atoms=0
              AND EXISTS (
                SELECT 1 FROM pos_internal_stock_hold_candidate_receipts a
                WHERE a.hold_id=h.hold_id AND a.outcome='HELD'
                  AND a.merchant_id=? AND a.store_id=?
                  AND a.product_id=? AND a.unit_id=?
                  AND a.requested_atoms=?
              )
            """)) {
            q.setLong(1,action == Action.RELEASE ? line.atoms() : 0);
            q.setLong(2,action == Action.FULFILL ? line.atoms() : 0);
            q.setObject(3,line.holdId());q.setLong(4,line.atoms());q.setLong(5,line.atoms());
            bind(q,6,line.scope());q.setLong(10,line.atoms());
            if(q.executeUpdate()!=1) throw new IllegalArgumentException(
                "Candidate hold stale, foreign, or previously settled");
        }
    }

    private static void updateBalance(Connection c, Line line, Action action) throws SQLException {
        try (var q=c.prepareStatement("""
            UPDATE pos_internal_stock_hold_candidate_balances
            SET reserved_atoms=reserved_atoms-?,on_hand_atoms=on_hand_atoms-?,version=version+1
            WHERE merchant_id=? AND store_id=? AND product_id=? AND unit_id=?
              AND reserved_atoms>=? AND on_hand_atoms>=? AND version<1000000000000
            """)) {
            q.setLong(1,line.atoms());
            q.setLong(2,action == Action.FULFILL ? line.atoms() : 0);
            bind(q,3,line.scope()); q.setLong(7,line.atoms()); q.setLong(8,line.atoms());
            if(q.executeUpdate()!=1) throw new IllegalStateException(
                "Candidate stock balance mismatch");
        }
    }

    private static void finalizeSettlement(Connection c, UUID event) throws SQLException {
        try (var q=c.prepareStatement("""
            UPDATE pos_internal_stock_hold_candidate_settlements
            SET outcome='APPLIED',result_hold_version=1
            WHERE request_id=? AND outcome='PENDING'
            """)) {
            q.setObject(1,event);
            if(q.executeUpdate()!=1) throw new IllegalStateException("Settlement not finalized");
        }
    }

    private static void insertSettledLine(Connection c,UUID request,UUID event,Line line)
            throws SQLException {
        try(var q=c.prepareStatement("""
            INSERT INTO pos_internal_stock_hold_candidate_batch_release_lines
              (request_id,line_number,hold_id,settlement_request_id)
            VALUES (?,?,?,?)
            """)) {
            q.setObject(1,request);q.setInt(2,line.number());
            q.setObject(3,line.holdId());q.setObject(4,event);
            if(q.executeUpdate()!=1) throw new IllegalStateException("Settlement line not persisted");
        }
    }

    private static void finalizeBatch(Connection c, UUID request, Action action) throws SQLException {
        try(var q=c.prepareStatement("""
            UPDATE pos_internal_stock_hold_candidate_batch_releases
            SET outcome=? WHERE request_id=? AND outcome='PENDING'
            """)) {
            q.setString(1,finalOutcome(action)); q.setObject(2,request);
            if(q.executeUpdate()!=1) throw new IllegalStateException("Basket settlement not finalizable");
        }
    }

    private static Settled readExisting(Connection c,UUID request) throws SQLException {
        try(var q=c.prepareStatement("""
            SELECT r.batch_id,r.line_count,r.outcome,r.action,b.merchant_id,b.store_id
            FROM pos_internal_stock_hold_candidate_batch_releases r
            JOIN pos_internal_stock_hold_candidate_batches b ON b.batch_id=r.batch_id
            WHERE r.request_id=?
            """)) {
            q.setObject(1,request);
            try(ResultSet r=q.executeQuery()) {
                if(!r.next()) {
                    throw new IllegalArgumentException("Batch already claimed or pending");
                }
                Action action=Action.valueOf(r.getString("action"));
                if(!finalOutcome(action).equals(r.getString("outcome"))) {
                    throw new IllegalArgumentException("Candidate settlement not finalized");
                }
                Settled result=new Settled(request,r.getObject("batch_id",UUID.class),
                    r.getObject("merchant_id",UUID.class),r.getObject("store_id",UUID.class),
                    r.getInt("line_count"),action);
                if(r.next()) throw new IllegalStateException("Duplicate candidate settlement");
                return result;
            }
        }
    }

    private static String finalOutcome(Action action) {
        return action == Action.RELEASE ? "RELEASED" : "FULFILLED";
    }

    private static void bind(PreparedStatement p,int i,Scope s) throws SQLException {
        p.setObject(i,s.merchantId());p.setObject(i+1,s.storeId());
        p.setObject(i+2,s.productId());p.setObject(i+3,s.unitId());
    }
}
