package com.fac.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.inventory.model.InternalStockHoldCandidateAdmission;
import com.fac.pos.inventory.model.InternalStockHoldCandidateAdmission.Outcome;
import com.fac.pos.inventory.model.StockMovementArithmetic.Scope;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Real PostgreSQL16 separate-connection race proof, NOT a production stock
 * ledger or authorization. Fixture seeds SIMULATION_ONLY_UNVERIFIED counts.
 */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false"
})
class InternalStockHoldCandidateAdmissionIntegrationTest {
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

    private Scope seedHypotheticalBalance(long onHand) {
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID product = UUID.randomUUID();
        UUID proposedUnit = UUID.randomUUID();
        Instant now = Instant.now();
        merchants.saveAndFlush(new Merchant(merchant,
            "HOLD-" + merchant.toString().substring(0, 8), "Candidate Merchant", now));
        stores.saveAndFlush(new Store(store, merchant, "STORE", "Candidate Store", now));
        products.saveAndFlush(new InternalCatalogProduct(product, merchant,
            "SKU-" + product.toString().substring(0, 8), "Candidate Product", now));
        jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_balances
              (merchant_id, store_id, product_id, unit_id, on_hand_atoms)
            VALUES (?, ?, ?, ?, ?)
            """, merchant, store, product, proposedUnit, onHand);
        return new Scope(merchant, store, product, proposedUnit);
    }

    private InternalStockHoldCandidateAdmission admission() {
        return new InternalStockHoldCandidateAdmission(dataSource);
    }

    private long count(Scope scope, String expression) {
        return jdbc.queryForObject("""
            SELECT %s FROM pos_internal_stock_hold_candidate_balances
            WHERE merchant_id = ? AND store_id = ? AND product_id = ? AND unit_id = ?
            """.formatted(expression), Long.class,
            scope.merchantId(), scope.storeId(), scope.productId(), scope.unitId());
    }

    private int receipts(Scope scope) {
        return jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_receipts
            WHERE merchant_id = ? AND store_id = ? AND product_id = ? AND unit_id = ?
            """, Integer.class,
            scope.merchantId(), scope.storeId(), scope.productId(), scope.unitId());
    }

    @Test
    void lastSingleItemAcrossTwoIndependentPostgresTransactionsHasExactlyOneWinner()
            throws Exception {
        Scope scope = seedHypotheticalBalance(1);
        var firstBackend = admission();
        var secondBackend = admission();
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            Future<Outcome> a = pool.submit(() -> {
                start.await();
                return firstBackend.place(UUID.randomUUID(), UUID.randomUUID(),
                    scope, 1).outcome();
            });
            Future<Outcome> b = pool.submit(() -> {
                start.await();
                return secondBackend.place(UUID.randomUUID(), UUID.randomUUID(),
                    scope, 1).outcome();
            });
            start.countDown();
            List<Outcome> actual = List.of(
                a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS));
            assertEquals(1, actual.stream().filter(x -> x == Outcome.HELD).count());
            assertEquals(1, actual.stream().filter(x -> x == Outcome.INSUFFICIENT).count());
            assertEquals(1, count(scope, "reserved_atoms"));
            assertEquals(1, count(scope, "on_hand_atoms"));
            assertEquals(1, count(scope, "version"));
            assertEquals(2, receipts(scope));
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void twentyConcurrentCashierRequestsNeverHoldMoreThanFiveAtoms()
            throws Exception {
        Scope scope = seedHypotheticalBalance(5);
        var gate = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(12);
        try {
            var jobs = new ArrayList<Future<Outcome>>();
            for (int i = 0; i < 20; i++) {
                jobs.add(pool.submit(() -> {
                    gate.await();
                    return admission().place(UUID.randomUUID(), UUID.randomUUID(),
                        scope, 1).outcome();
                }));
            }
            gate.countDown();
            int successes = 0;
            for (var job : jobs) {
                if (job.get(60, TimeUnit.SECONDS) == Outcome.HELD) successes++;
            }
            assertEquals(5, successes);
            assertEquals(5, count(scope, "reserved_atoms"));
            assertEquals(5, count(scope, "on_hand_atoms"));
            assertEquals(5, count(scope, "version"));
            assertEquals(20, receipts(scope));
        } finally {
            gate.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentSameRequestIdReplaysOneReceiptWithoutDoubleReserving()
            throws Exception {
        Scope scope = seedHypotheticalBalance(1);
        UUID request = UUID.randomUUID(), hold = UUID.randomUUID();
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> {
                start.await();
                return admission().place(request, hold, scope, 1);
            });
            var b = pool.submit(() -> {
                start.await();
                return admission().place(request, hold, scope, 1);
            });
            start.countDown();
            var one = a.get(30, TimeUnit.SECONDS);
            var two = b.get(30, TimeUnit.SECONDS);
            assertEquals(one, two);
            assertEquals(Outcome.HELD, one.outcome());
            assertEquals(1, count(scope, "reserved_atoms"));
            assertEquals(1, receipts(scope));
            // Different backend process/restart with identical key is stable.
            assertEquals(one, new InternalStockHoldCandidateAdmission(dataSource)
                .place(request, hold, scope, 1));
            assertEquals(1, count(scope, "version"));
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentSameRequestAndHoldNeverLeaksTheOtherUniqueIndexConflict()
            throws Exception {
        Scope scope = seedHypotheticalBalance(24);
        var firstInstance = admission();
        var secondInstance = admission();
        var pool = Executors.newFixedThreadPool(2);
        try {
            // The request_id AND hold_id indexes race independently. A
            // repeated identical request must resolve to the original
            // receipt regardless of which unique index arbitrates first.
            for (int attempt = 0; attempt < 24; attempt++) {
                UUID request = UUID.randomUUID();
                UUID hold = UUID.randomUUID();
                var gate = new CountDownLatch(1);
                Future<InternalStockHoldCandidateAdmission.Receipt> a = pool.submit(() -> {
                    gate.await();
                    return firstInstance.place(request, hold, scope, 1);
                });
                Future<InternalStockHoldCandidateAdmission.Receipt> b = pool.submit(() -> {
                    gate.await();
                    return secondInstance.place(request, hold, scope, 1);
                });
                gate.countDown();
                var first = a.get(30, TimeUnit.SECONDS);
                var second = b.get(30, TimeUnit.SECONDS);
                assertEquals(first, second);
                assertEquals(Outcome.HELD, first.outcome());
            }
            assertEquals(24, count(scope, "reserved_atoms"));
            assertEquals(24, count(scope, "version"));
            assertEquals(24, receipts(scope));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void sameIdWithChangedHoldQuantityOrScopeFailsWithoutAnySecondDebit() {
        Scope scope = seedHypotheticalBalance(9);
        Scope another = seedHypotheticalBalance(9);
        UUID request = UUID.randomUUID(), hold = UUID.randomUUID();
        assertEquals(Outcome.HELD, admission().place(
            request, hold, scope, 2).outcome());
        assertThrows(IllegalArgumentException.class, () -> admission().place(
            request, UUID.randomUUID(), scope, 2));
        assertThrows(IllegalArgumentException.class, () -> admission().place(
            request, hold, scope, 3));
        assertThrows(IllegalArgumentException.class, () -> admission().place(
            request, hold, another, 2));
        assertThrows(IllegalStateException.class, () -> admission().place(
            UUID.randomUUID(), hold, scope, 1));
        assertEquals(2, count(scope, "reserved_atoms"));
        assertEquals(0, count(another, "reserved_atoms"));
        assertEquals(1, receipts(scope));
        assertEquals(0, receipts(another));
    }

    @Test
    void insufficientOutcomePersistsForSameIdEvenWhenStockChangesLater() {
        Scope scope = seedHypotheticalBalance(0);
        UUID request = UUID.randomUUID(), hold = UUID.randomUUID();
        var rejected = admission().place(request, hold, scope, 1);
        assertEquals(Outcome.INSUFFICIENT, rejected.outcome());
        assertEquals(0, count(scope, "reserved_atoms"));
        jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_balances
            SET on_hand_atoms = 2
            WHERE merchant_id = ? AND store_id = ? AND product_id = ? AND unit_id = ?
            """, scope.merchantId(), scope.storeId(), scope.productId(), scope.unitId());
        assertEquals(rejected, admission().place(request, hold, scope, 1));
        assertEquals(0, count(scope, "reserved_atoms"));
        assertEquals(Outcome.HELD, admission().place(
            UUID.randomUUID(), UUID.randomUUID(), scope, 1).outcome());
        assertEquals(1, count(scope, "reserved_atoms"));
    }

    @Test
    void checkConstraintsAndForeignScopesFailClosedBeforeDoubleHold() {
        Scope scope = seedHypotheticalBalance(1);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_balances
            SET reserved_atoms = 2
            WHERE merchant_id = ? AND store_id = ? AND product_id = ? AND unit_id = ?
            """, scope.merchantId(), scope.storeId(), scope.productId(), scope.unitId()));
        assertEquals(0, count(scope, "reserved_atoms"));
        Scope forged = new Scope(UUID.randomUUID(), scope.storeId(),
            scope.productId(), scope.unitId());
        assertThrows(IllegalStateException.class, () -> admission().place(
            UUID.randomUUID(), UUID.randomUUID(), forged, 1));
        assertEquals(0, count(scope, "reserved_atoms"));
        assertEquals(0, receipts(scope));
        assertEquals(Outcome.HELD, admission().place(
            UUID.randomUUID(), UUID.randomUUID(), scope, 1).outcome());
    }

    @Test
    void malformedQuantityNeverCreatesReceiptOrDebitsAnyStock() {
        Scope scope = seedHypotheticalBalance(1);
        for (long atoms : new long[]{0, -1, 1_000_000_000_001L, Long.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> admission().place(
                UUID.randomUUID(), UUID.randomUUID(), scope, atoms));
        }
        assertEquals(0, count(scope, "reserved_atoms"));
        assertEquals(0, receipts(scope));
    }
}
