package com.fac.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.inventory.model.InternalStockHoldCandidateAdmission;
import com.fac.pos.inventory.model.InternalStockHoldCandidateConsistency;
import com.fac.pos.inventory.model.InternalStockHoldCandidateConsistency.Result;
import com.fac.pos.inventory.model.InternalStockHoldCandidateSettlement;
import com.fac.pos.inventory.model.InternalStockHoldCandidateSettlement.Action;
import com.fac.pos.inventory.model.StockMovementArithmetic.Scope;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Real PostgreSQL 16, not an approved inventory/payment integration. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false"
})
class InternalStockHoldCandidateSettlementIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;
    @Autowired MerchantRepository merchants;
    @Autowired StoreRepository stores;
    @Autowired InternalCatalogProductRepository products;

    private Scope seed(long onHand) {
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
        UUID product = UUID.randomUUID(), unit = UUID.randomUUID();
        Instant now = Instant.now();
        merchants.saveAndFlush(new Merchant(merchant,
            "SETTLE-" + merchant.toString().substring(0, 8), "Candidate Merchant", now));
        stores.saveAndFlush(new Store(store, merchant, "S-SETTLE", "Candidate Store", now));
        products.saveAndFlush(new InternalCatalogProduct(product, merchant,
            "SKU-" + product.toString().substring(0, 8), "Candidate Product", now));
        jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_balances
              (merchant_id, store_id, product_id, unit_id, on_hand_atoms)
            VALUES (?, ?, ?, ?, ?)
            """, merchant, store, product, unit, onHand);
        return new Scope(merchant, store, product, unit);
    }

    private InternalStockHoldCandidateAdmission admission() {
        return new InternalStockHoldCandidateAdmission(dataSource);
    }

    private InternalStockHoldCandidateSettlement settlement() {
        return new InternalStockHoldCandidateSettlement(dataSource);
    }

    private UUID place(Scope scope, long atoms) {
        UUID holdId = UUID.randomUUID();
        assertEquals(InternalStockHoldCandidateAdmission.Outcome.HELD,
            admission().place(UUID.randomUUID(), holdId, scope, atoms).outcome());
        return holdId;
    }

    private long balance(Scope scope, String column) {
        if (!java.util.Set.of("on_hand_atoms", "reserved_atoms", "version").contains(column)) {
            throw new IllegalArgumentException("Unknown balance column");
        }
        return jdbc.queryForObject(("""
            SELECT %s FROM pos_internal_stock_hold_candidate_balances
            WHERE merchant_id = ? AND store_id = ? AND product_id = ? AND unit_id = ?
            """).formatted(column), Long.class,
            scope.merchantId(), scope.storeId(), scope.productId(), scope.unitId());
    }

    private long hold(UUID holdId, String column) {
        if (!java.util.Set.of("original_atoms", "remaining_atoms", "released_atoms",
                "fulfilled_atoms", "hold_version").contains(column)) {
            throw new IllegalArgumentException("Unknown hold column");
        }
        return jdbc.queryForObject(("""
            SELECT %s FROM pos_internal_stock_hold_candidate_states WHERE hold_id = ?
            """).formatted(column), Long.class, holdId);
    }

    private int eventCount(UUID holdId) {
        return jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_settlements
            WHERE hold_id = ?
            """, Integer.class, holdId);
    }

    @Test
    void partialReleaseThenFulfillMaintainsPerHoldAndAggregateConservation() {
        Scope scope = seed(10);
        UUID holdId = place(scope, 6);
        assertEquals(6, hold(holdId, "original_atoms"));
        assertEquals(6, hold(holdId, "remaining_atoms"));
        assertEquals(6, balance(scope, "reserved_atoms"));

        var release = settlement().apply(UUID.randomUUID(), holdId, scope,
            0, Action.RELEASE, 2);
        assertEquals(1, release.resultHoldVersion());
        assertEquals(4, hold(holdId, "remaining_atoms"));
        assertEquals(2, hold(holdId, "released_atoms"));
        assertEquals(10, balance(scope, "on_hand_atoms"));

        var fulfill = settlement().apply(UUID.randomUUID(), holdId, scope,
            1, Action.FULFILL, 3);
        assertEquals(2, fulfill.resultHoldVersion());
        assertEquals(6, hold(holdId, "original_atoms"));
        assertEquals(1, hold(holdId, "remaining_atoms"));
        assertEquals(2, hold(holdId, "released_atoms"));
        assertEquals(3, hold(holdId, "fulfilled_atoms"));
        assertEquals(1, balance(scope, "reserved_atoms"));
        assertEquals(7, balance(scope, "on_hand_atoms"));
        assertEquals(3, balance(scope, "version"));
        assertEquals(2, eventCount(holdId));
    }

    @Test
    void identicalSuccessfulRequestIdCanReplayAfterRestartAndLaterSettlements() {
        Scope scope = seed(8);
        UUID holdId = place(scope, 4), request = UUID.randomUUID();
        var original = settlement().apply(request, holdId, scope, 0, Action.RELEASE, 2);
        assertEquals(original, new InternalStockHoldCandidateSettlement(dataSource)
            .apply(request, holdId, scope, 0, Action.RELEASE, 2));
        settlement().apply(UUID.randomUUID(), holdId, scope, 1, Action.FULFILL, 2);
        assertEquals(original, settlement().apply(
            request, holdId, scope, 0, Action.RELEASE, 2));
        assertEquals(0, balance(scope, "reserved_atoms"));
        assertEquals(6, balance(scope, "on_hand_atoms"));
        assertEquals(2, eventCount(holdId));
    }

    @Test
    void twoBackendConnectionsCannotBothConsumeTheFinalAtomOfSameHold()
            throws Exception {
        Scope scope = seed(1);
        UUID holdId = place(scope, 1);
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var release = pool.submit(() -> {
                start.await();
                try {
                    settlement().apply(UUID.randomUUID(), holdId, scope,
                        0, Action.RELEASE, 1);
                    return true;
                } catch (IllegalArgumentException denied) {
                    return false;
                }
            });
            var fulfill = pool.submit(() -> {
                start.await();
                try {
                    settlement().apply(UUID.randomUUID(), holdId, scope,
                        0, Action.FULFILL, 1);
                    return true;
                } catch (IllegalArgumentException denied) {
                    return false;
                }
            });
            start.countDown();
            assertEquals(1, (release.get(30, TimeUnit.SECONDS) ? 1 : 0)
                + (fulfill.get(30, TimeUnit.SECONDS) ? 1 : 0));
            assertEquals(0, hold(holdId, "remaining_atoms"));
            assertEquals(1, hold(holdId, "released_atoms")
                + hold(holdId, "fulfilled_atoms"));
            assertEquals(0, balance(scope, "reserved_atoms"));
            assertEquals(1 - hold(holdId, "fulfilled_atoms"),
                balance(scope, "on_hand_atoms"));
            assertEquals(2, balance(scope, "version"));
            assertEquals(1, eventCount(holdId));
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void otherHoldDoesNotGrantPermissionToOverReleaseThisHold() {
        Scope scope = seed(10);
        UUID a = place(scope, 2), b = place(scope, 5);
        assertEquals(7, balance(scope, "reserved_atoms"));
        assertThrows(IllegalArgumentException.class, () -> settlement().apply(
            UUID.randomUUID(), a, scope, 0, Action.RELEASE, 3));
        assertEquals(2, hold(a, "remaining_atoms"));
        assertEquals(5, hold(b, "remaining_atoms"));
        assertEquals(7, balance(scope, "reserved_atoms"));
        assertEquals(0, eventCount(a));
    }

    @Test
    void foreignScopeOrUnknownHoldCannotMutateHeldQuantity() {
        Scope scope = seed(5), foreign = seed(3);
        UUID holdId = place(scope, 2);
        assertThrows(IllegalArgumentException.class, () -> settlement().apply(
            UUID.randomUUID(), holdId, foreign, 0, Action.RELEASE, 1));
        assertThrows(IllegalStateException.class, () -> settlement().apply(
            UUID.randomUUID(), UUID.randomUUID(), scope, 0, Action.RELEASE, 1));
        assertEquals(2, balance(scope, "reserved_atoms"));
        assertEquals(0, balance(foreign, "reserved_atoms"));
        assertEquals(0, eventCount(holdId));
    }

    @Test
    void staleOrOverConsumedHoldVersionsNeverSilentlyRetryOrDoubleFulfill() {
        Scope scope = seed(5);
        UUID holdId = place(scope, 4);
        settlement().apply(UUID.randomUUID(), holdId, scope, 0, Action.FULFILL, 3);
        assertThrows(IllegalArgumentException.class, () -> settlement().apply(
            UUID.randomUUID(), holdId, scope, 0, Action.RELEASE, 1));
        assertThrows(IllegalArgumentException.class, () -> settlement().apply(
            UUID.randomUUID(), holdId, scope, 1, Action.FULFILL, 2));
        assertEquals(1, hold(holdId, "remaining_atoms"));
        assertEquals(3, hold(holdId, "fulfilled_atoms"));
        assertEquals(1, balance(scope, "reserved_atoms"));
        assertEquals(2, balance(scope, "on_hand_atoms"));
        assertEquals(1, eventCount(holdId));
    }

    @Test
    void alteredRequestFingerprintNeverReusesPreviousSuccessfulReceipt() {
        Scope scope = seed(8), foreign = seed(3);
        UUID holdId = place(scope, 5), request = UUID.randomUUID();
        settlement().apply(request, holdId, scope, 0, Action.RELEASE, 1);
        assertThrows(IllegalArgumentException.class, () -> settlement().apply(
            request, holdId, scope, 0, Action.FULFILL, 1));
        assertThrows(IllegalArgumentException.class, () -> settlement().apply(
            request, holdId, scope, 0, Action.RELEASE, 2));
        assertThrows(IllegalArgumentException.class, () -> settlement().apply(
            request, holdId, scope, 1, Action.RELEASE, 1));
        assertThrows(IllegalArgumentException.class, () -> settlement().apply(
            request, holdId, foreign, 0, Action.RELEASE, 1));
        assertThrows(IllegalArgumentException.class, () -> settlement().apply(
            request, UUID.randomUUID(), scope, 0, Action.RELEASE, 1));
        assertEquals(4, hold(holdId, "remaining_atoms"));
        assertEquals(4, balance(scope, "reserved_atoms"));
        assertEquals(1, eventCount(holdId));
    }

    @Test
    void closedHoldCanNeverBeSettledTwiceOrReopened() {
        Scope scope = seed(3);
        UUID holdId = place(scope, 1);
        settlement().apply(UUID.randomUUID(), holdId, scope, 0, Action.RELEASE, 1);
        assertThrows(IllegalArgumentException.class, () -> settlement().apply(
            UUID.randomUUID(), holdId, scope, 1, Action.FULFILL, 1));
        assertEquals(0, hold(holdId, "remaining_atoms"));
        assertEquals(1, hold(holdId, "released_atoms"));
        assertEquals(0, hold(holdId, "fulfilled_atoms"));
    }

    @Test
    void failedAggregateUpdateRollsBackHoldAndPendingReceiptTogether() {
        Scope scope = seed(5);
        UUID holdId = place(scope, 4);
        // Intentionally corrupt ONLY this synthetic candidate aggregate row.
        jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_balances
            SET reserved_atoms = 0
            WHERE merchant_id = ? AND store_id = ? AND product_id = ? AND unit_id = ?
            """, scope.merchantId(), scope.storeId(), scope.productId(), scope.unitId());
        UUID request = UUID.randomUUID();
        assertThrows(IllegalStateException.class, () -> settlement().apply(
            request, holdId, scope, 0, Action.RELEASE, 2));
        assertEquals(4, hold(holdId, "remaining_atoms"));
        assertEquals(0, hold(holdId, "released_atoms"));
        assertEquals(0, eventCount(holdId));
        jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_balances
            SET reserved_atoms = 4
            WHERE merchant_id = ? AND store_id = ? AND product_id = ? AND unit_id = ?
            """, scope.merchantId(), scope.storeId(), scope.productId(), scope.unitId());
        assertEquals(1, settlement().apply(
            request, holdId, scope, 0, Action.RELEASE, 2).resultHoldVersion());
        assertEquals(2, hold(holdId, "remaining_atoms"));
    }

    @Test
    void checkConstraintsAndAppendOnlyTriggerPreventReceiptForgery() {
        Scope scope = seed(3);
        UUID holdId = place(scope, 2), request = UUID.randomUUID();
        settlement().apply(request, holdId, scope, 0, Action.RELEASE, 1);
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_states
            SET released_atoms = 10 WHERE hold_id = ?
            """, holdId));
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_settlements
            SET action = 'FULFILL' WHERE request_id = ?
            """, request));
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            DELETE FROM pos_internal_stock_hold_candidate_settlements
            WHERE request_id = ?
            """, request));
        // PostgreSQL CHECK treats NULL as UNKNOWN (accepted) unless the
        // APPLIED branch explicitly demands result_hold_version IS NOT NULL.
        // A forged finalized receipt with a missing result version must fail.
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_settlements
              (request_id, hold_id, action, requested_atoms,
               expected_hold_version, outcome, result_hold_version)
            VALUES (?, ?, 'RELEASE', 1, 25, 'APPLIED', NULL)
            """, UUID.randomUUID(), holdId));
        // A mathematically valid non-NULL result must also NOT be allowed
        // to bypass the mandatory PENDING->APPLIED transition on INSERT.
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_settlements
              (request_id, hold_id, action, requested_atoms,
               expected_hold_version, outcome, result_hold_version)
            VALUES (?, ?, 'RELEASE', 1, 25, 'APPLIED', 26)
            """, UUID.randomUUID(), holdId));
        assertEquals(1, hold(holdId, "released_atoms"));
        assertEquals(1, eventCount(holdId));
    }

    @Test
    void insufficientAdmissionNeverProducesASettleableHold() {
        Scope scope = seed(0);
        UUID holdId = UUID.randomUUID();
        assertEquals(InternalStockHoldCandidateAdmission.Outcome.INSUFFICIENT,
            admission().place(UUID.randomUUID(), holdId, scope, 1).outcome());
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_states
            WHERE hold_id = ?
            """, Integer.class, holdId));
        assertThrows(IllegalStateException.class, () -> settlement().apply(
            UUID.randomUUID(), holdId, scope, 0, Action.RELEASE, 1));
        assertEquals(0, balance(scope, "reserved_atoms"));
    }

    @Test
    void malformedInputCannotCreateAnEventOrAdjustStock() {
        Scope scope = seed(2);
        UUID holdId = place(scope, 1);
        for (long invalid : new long[]{0, -1, 1000000000001L, Long.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> settlement().apply(
                UUID.randomUUID(), holdId, scope, 0, Action.RELEASE, invalid));
        }
        assertThrows(IllegalArgumentException.class, () -> settlement().apply(
            UUID.randomUUID(), holdId, scope, -1, Action.RELEASE, 1));
        assertThrows(IllegalArgumentException.class, () -> settlement().apply(
            UUID.randomUUID(), holdId, scope, Long.MAX_VALUE, Action.RELEASE, 1));
        assertThrows(NullPointerException.class, () -> settlement().apply(
            null, holdId, scope, 0, Action.RELEASE, 1));
        assertThrows(NullPointerException.class, () -> settlement().apply(
            UUID.randomUUID(), null, scope, 0, Action.RELEASE, 1));
        assertThrows(NullPointerException.class, () -> settlement().apply(
            UUID.randomUUID(), holdId, null, 0, Action.RELEASE, 1));
        assertThrows(NullPointerException.class, () -> settlement().apply(
            UUID.randomUUID(), holdId, scope, 0, null, 1));
        assertEquals(1, balance(scope, "reserved_atoms"));
        assertEquals(0, eventCount(holdId));
    }

    @Test
    void scopedCandidateConsistencyTracksPartialSettlementAndDeniedReceipts() {
        Scope scope = seed(10), foreign = seed(2);
        var consistency = new InternalStockHoldCandidateConsistency(dataSource);
        assertEquals(Result.CONSISTENT, consistency.inspect(scope));
        assertEquals(Result.MISSING_BALANCE, consistency.inspect(new Scope(
            scope.merchantId(), scope.storeId(), scope.productId(), UUID.randomUUID())));
        UUID first = place(scope, 6), second = place(scope, 3);
        assertEquals(InternalStockHoldCandidateAdmission.Outcome.INSUFFICIENT,
            admission().place(UUID.randomUUID(), UUID.randomUUID(), scope, 2).outcome());
        place(foreign, 2);
        assertEquals(Result.CONSISTENT, consistency.inspect(scope));
        settlement().apply(UUID.randomUUID(), first, scope, 0, Action.RELEASE, 2);
        settlement().apply(UUID.randomUUID(), first, scope, 1, Action.FULFILL, 4);
        settlement().apply(UUID.randomUUID(), second, scope, 0, Action.RELEASE, 1);
        assertEquals(2, balance(scope, "reserved_atoms"));
        assertEquals(Result.CONSISTENT, consistency.inspect(scope));
        assertEquals(Result.CONSISTENT, consistency.inspect(foreign));
    }

    @Test
    void scopedCandidateConsistencyDetectsAggregateDriftWithoutRepair() {
        Scope scope = seed(10), foreign = seed(3);
        UUID holdId = place(scope, 4);
        jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_balances
            SET reserved_atoms=3 WHERE merchant_id=? AND store_id=?
                AND product_id=? AND unit_id=?
            """, scope.merchantId(), scope.storeId(), scope.productId(), scope.unitId());
        var consistency = new InternalStockHoldCandidateConsistency(dataSource);
        assertEquals(Result.INCONSISTENT, consistency.inspect(scope));
        assertEquals(Result.CONSISTENT, consistency.inspect(foreign));
        assertEquals(3, balance(scope, "reserved_atoms"));
        assertEquals(4, hold(holdId, "remaining_atoms"));
    }

    @Test
    void zeroReservedDoesNotHideMissingHeldStateOrCommittedPendingReceipt() {
        Scope missing = seed(10), pending = seed(10);
        UUID holdId = place(missing, 2);
        jdbc.update("DELETE FROM pos_internal_stock_hold_candidate_states WHERE hold_id=?", holdId);
        jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_balances
            SET reserved_atoms=0 WHERE merchant_id=? AND store_id=?
                AND product_id=? AND unit_id=?
            """, missing.merchantId(), missing.storeId(), missing.productId(), missing.unitId());
        jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_receipts
                (request_id, hold_id, merchant_id, store_id, product_id, unit_id,
                 requested_atoms, outcome, created_at)
            VALUES (?, ?, ?, ?, ?, ?, 1, 'PENDING', CURRENT_TIMESTAMP)
            """, UUID.randomUUID(), UUID.randomUUID(), pending.merchantId(),
            pending.storeId(), pending.productId(), pending.unitId());
        var consistency = new InternalStockHoldCandidateConsistency(dataSource);
        assertEquals(Result.INCONSISTENT, consistency.inspect(missing));
        assertEquals(Result.INCONSISTENT, consistency.inspect(pending));
        assertEquals(0, balance(missing, "reserved_atoms"));
        assertEquals(0, balance(pending, "reserved_atoms"));
    }


    @Test
    void consistencyDetectsReleaseFulfillmentDriftEvenWhenConservationAndVersionsMatch() {
        Scope scope = seed(10), foreign = seed(3);
        UUID holdId = place(scope, 6);
        settlement().apply(UUID.randomUUID(), holdId, scope, 0, Action.RELEASE, 2);
        settlement().apply(UUID.randomUUID(), holdId, scope, 1, Action.FULFILL, 3);
        var consistency = new InternalStockHoldCandidateConsistency(dataSource);
        assertEquals(Result.CONSISTENT, consistency.inspect(scope));
        assertEquals(1, jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_states
            SET released_atoms=3, fulfilled_atoms=2 WHERE hold_id=?
            """, holdId));
        assertEquals(1, balance(scope, "reserved_atoms"));
        assertEquals(1, hold(holdId, "remaining_atoms"));
        assertEquals(2, hold(holdId, "hold_version"));
        assertEquals(Result.INCONSISTENT, consistency.inspect(scope));
        assertEquals(Result.CONSISTENT, consistency.inspect(foreign));
        assertEquals(3, hold(holdId, "released_atoms"));
        assertEquals(2, hold(holdId, "fulfilled_atoms"));
        assertEquals(2, eventCount(holdId));
    }

    @Test
    void consistencyRejectsDuplicateOrGappedAppliedVersionsEvenWhenTotalsMatch() {
        for (long secondVersion : new long[]{0, 2}) {
            Scope scope = seed(10);
            UUID holdId = place(scope, 4);
            settlement().apply(UUID.randomUUID(), holdId, scope, 0, Action.RELEASE, 1);
            // A synthetic writer can advance the state and finalize a receipt
            // whose own CHECKs are valid, but whose version sequence is not.
            UUID request = UUID.randomUUID();
            assertEquals(1, jdbc.update("""
                INSERT INTO pos_internal_stock_hold_candidate_settlements
                  (request_id, hold_id, action, requested_atoms, expected_hold_version)
                VALUES (?, ?, 'RELEASE', 1, ?)
                """, request, holdId, secondVersion));
            assertEquals(1, jdbc.update("""
                UPDATE pos_internal_stock_hold_candidate_settlements
                SET outcome='APPLIED', result_hold_version=? WHERE request_id=?
                """, secondVersion + 1, request));
            assertEquals(1, jdbc.update("""
                UPDATE pos_internal_stock_hold_candidate_states
                SET released_atoms=2, remaining_atoms=2, hold_version=2 WHERE hold_id=?
                """, holdId));
            assertEquals(1, jdbc.update("""
                UPDATE pos_internal_stock_hold_candidate_balances
                SET reserved_atoms=2, version=3
                WHERE merchant_id=? AND store_id=? AND product_id=? AND unit_id=?
                """, scope.merchantId(), scope.storeId(), scope.productId(), scope.unitId()));
            var consistency = new InternalStockHoldCandidateConsistency(dataSource);
            assertEquals(Result.INCONSISTENT, consistency.inspect(scope));
            assertEquals(2, eventCount(holdId));
            assertEquals(2, balance(scope, "reserved_atoms"));
            assertEquals(2, hold(holdId, "released_atoms"));
        }
    }

    @Test
    void consistencyRejectsCommittedPendingSettlementAndMissingVersionEvidence() {
        Scope pending = seed(5), missing = seed(5), clean = seed(5);
        UUID pendingHold = place(pending, 2), missingHold = place(missing, 2);
        place(clean, 2);
        assertEquals(1, jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_settlements
              (request_id, hold_id, action, requested_atoms, expected_hold_version)
            VALUES (?, ?, 'FULFILL', 1, 0)
            """, UUID.randomUUID(), pendingHold));
        assertEquals(1, jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_states
            SET hold_version=1 WHERE hold_id=?
            """, missingHold));
        var consistency = new InternalStockHoldCandidateConsistency(dataSource);
        assertEquals(Result.INCONSISTENT, consistency.inspect(pending));
        assertEquals(Result.INCONSISTENT, consistency.inspect(missing));
        assertEquals(Result.CONSISTENT, consistency.inspect(clean));
        assertEquals(2, balance(pending, "reserved_atoms"));
        assertEquals(1, eventCount(pendingHold));
        assertEquals(0, eventCount(missingHold));
        assertEquals(1, hold(missingHold, "hold_version"));
    }

}
