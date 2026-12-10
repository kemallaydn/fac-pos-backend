package com.fac.pos.inventory.model;

import com.fac.pos.inventory.model.StockMovementArithmetic.Scope;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import javax.sql.DataSource;

/**
 * Read-only SIMULATION_ONLY_UNVERIFIED diagnostic, not an inventory ledger,
 * stock availability check, authorization decision or settlement command.
 * Deliberately not a Spring bean or an HTTP endpoint.
 */
public final class InternalStockHoldCandidateConsistency {
    private final DataSource dataSource;

    public InternalStockHoldCandidateConsistency(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource);
    }

    public enum Result {
        MISSING_BALANCE, INCONSISTENT, CONSISTENT
    }

    /**
     * Compare one exact candidate balance with the remaining quantities of
     * its HELD receipts. A single PostgreSQL statement observes one snapshot,
     * including during concurrent atomic admissions and settlements.
     * A missing balance is never treated as a valid zero balance.
     * This does not prove event history, actual inventory or permission.
     */
    public Result inspect(Scope scope) {
        Objects.requireNonNull(scope);
        try (Connection connection = dataSource.getConnection();
             var query = connection.prepareStatement("""
                 SELECT CASE
                   WHEN count(r.hold_id) FILTER (
                     WHERE r.outcome = 'PENDING'
                        OR (r.outcome = 'HELD' AND
                            (s.hold_id IS NULL OR s.original_atoms <> r.requested_atoms))
                        OR (r.outcome <> 'HELD' AND s.hold_id IS NOT NULL)
                   ) > 0 THEN 'INCONSISTENT'
                   WHEN b.reserved_atoms::numeric <> COALESCE(
                     sum(s.remaining_atoms) FILTER (WHERE r.outcome = 'HELD'), 0)
                     THEN 'INCONSISTENT'
                   ELSE 'CONSISTENT'
                 END AS consistency
                 FROM pos_internal_stock_hold_candidate_balances b
                 LEFT JOIN pos_internal_stock_hold_candidate_receipts r
                   ON r.merchant_id = b.merchant_id AND r.store_id = b.store_id
                   AND r.product_id = b.product_id AND r.unit_id = b.unit_id
                 LEFT JOIN pos_internal_stock_hold_candidate_states s
                   ON s.hold_id = r.hold_id
                 WHERE b.merchant_id = ? AND b.store_id = ?
                   AND b.product_id = ? AND b.unit_id = ?
                 GROUP BY b.reserved_atoms
                 """)) {
            query.setObject(1, scope.merchantId());
            query.setObject(2, scope.storeId());
            query.setObject(3, scope.productId());
            query.setObject(4, scope.unitId());
            try (var rows = query.executeQuery()) {
                if (!rows.next()) return Result.MISSING_BALANCE;
                Result result = Result.valueOf(rows.getString("consistency"));
                if (rows.next()) throw new IllegalStateException("Nonunique candidate balance");
                return result;
            }
        } catch (SQLException failure) {
            throw new IllegalStateException("Candidate consistency query failed", failure);
        }
    }
}
