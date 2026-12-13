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
     * Compare one exact candidate balance with its HELD states and reconcile
     * each hold's released/fulfilled atoms and version with applied events.
     * One PostgreSQL statement observes one snapshot, including during atomic
     * admissions and settlements. A missing balance is not a valid zero balance.
     * This is an invariant check, not proof of actual inventory or permission.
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
                        OR (r.outcome = 'HELD' AND (
                             e.pending_count > 0
                             OR s.released_atoms::numeric <> e.released_atoms
                             OR s.fulfilled_atoms::numeric <> e.fulfilled_atoms
                             OR s.hold_version <> e.applied_count
                             OR e.applied_count <> e.distinct_versions
                             OR (e.applied_count > 0 AND
                                 (e.first_version <> 0 OR
                                  e.last_version <> s.hold_version - 1))
                           ))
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
                 LEFT JOIN LATERAL (
                   SELECT count(*) FILTER (WHERE outcome = 'PENDING') AS pending_count,
                          count(*) FILTER (WHERE outcome = 'APPLIED') AS applied_count,
                          count(DISTINCT expected_hold_version)
                            FILTER (WHERE outcome = 'APPLIED') AS distinct_versions,
                          min(expected_hold_version)
                            FILTER (WHERE outcome = 'APPLIED') AS first_version,
                          max(expected_hold_version)
                            FILTER (WHERE outcome = 'APPLIED') AS last_version,
                          COALESCE(sum(requested_atoms)
                            FILTER (WHERE outcome = 'APPLIED' AND action = 'RELEASE'), 0)
                            AS released_atoms,
                          COALESCE(sum(requested_atoms)
                            FILTER (WHERE outcome = 'APPLIED' AND action = 'FULFILL'), 0)
                            AS fulfilled_atoms
                   FROM pos_internal_stock_hold_candidate_settlements
                   WHERE hold_id = s.hold_id
                 ) e ON true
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
