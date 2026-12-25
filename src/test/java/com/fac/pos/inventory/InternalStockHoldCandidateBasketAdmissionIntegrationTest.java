package com.fac.pos.inventory;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.inventory.model.InternalStockHoldCandidateAdmission;
import com.fac.pos.inventory.model.InternalStockHoldCandidateBasketAdmission;
import com.fac.pos.inventory.model.InternalStockHoldCandidateBasketSettlement;
import com.fac.pos.inventory.model.InternalStockHoldCandidateSettlement;
import com.fac.pos.inventory.model.InternalStockHoldCandidateSettlement.Action;
import com.fac.pos.inventory.model.InternalStockHoldCandidateBasketAdmission.Line;
import com.fac.pos.inventory.model.InternalStockHoldCandidateBasketAdmission.Outcome;
import com.fac.pos.inventory.model.StockMovementArithmetic.Scope;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import java.time.Instant;
import java.util.List;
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

/** LEG-034: real PostgreSQL 16 basket concurrency proof, NOT actual checkout. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false"
})
class InternalStockHoldCandidateBasketAdmissionIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES =
        new PostgreSQLContainer("postgres:16-alpine");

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

    private record Pair(Scope a, Scope b) {}

    private Pair seed(long firstAtoms, long secondAtoms) {
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
        UUID p1 = UUID.randomUUID(), p2 = UUID.randomUUID();
        UUID u1 = UUID.randomUUID(), u2 = UUID.randomUUID();
        Instant now = Instant.now();
        merchants.saveAndFlush(new Merchant(merchant,
            "BATCH-" + merchant.toString().substring(0, 8), "Candidate Merchant", now));
        stores.saveAndFlush(new Store(store, merchant, "CART", "Candidate Store", now));
        products.saveAndFlush(new InternalCatalogProduct(p1, merchant,
            "SKU-" + p1.toString().substring(0, 8), "Candidate A", now));
        products.saveAndFlush(new InternalCatalogProduct(p2, merchant,
            "SKU-" + p2.toString().substring(0, 8), "Candidate B", now));
        var a = new Scope(merchant, store, p1, u1);
        var b = new Scope(merchant, store, p2, u2);
        putBalance(a, firstAtoms);
        putBalance(b, secondAtoms);
        return new Pair(a, b);
    }

    private void putBalance(Scope scope, long onHand) {
        jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_balances
              (merchant_id, store_id, product_id, unit_id, on_hand_atoms)
            VALUES (?, ?, ?, ?, ?)
            """, scope.merchantId(), scope.storeId(), scope.productId(),
            scope.unitId(), onHand);
    }

    private void updateOnHand(Scope scope, long onHand) {
        jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_balances
            SET on_hand_atoms = ? WHERE merchant_id = ? AND store_id = ?
              AND product_id = ? AND unit_id = ?
            """, onHand, scope.merchantId(), scope.storeId(),
            scope.productId(), scope.unitId());
    }

    private long balance(Scope scope, String field) {
        if (!java.util.Set.of("reserved_atoms", "on_hand_atoms", "version")
                .contains(field)) throw new IllegalArgumentException("Invalid test field");
        return jdbc.queryForObject(("""
            SELECT %s FROM pos_internal_stock_hold_candidate_balances
            WHERE merchant_id = ? AND store_id = ? AND product_id = ? AND unit_id = ?
            """).formatted(field), Long.class, scope.merchantId(), scope.storeId(),
            scope.productId(), scope.unitId());
    }

    private int receipts(Scope scope) {
        return jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_receipts
            WHERE merchant_id = ? AND store_id = ? AND product_id = ? AND unit_id = ?
            """, Integer.class, scope.merchantId(), scope.storeId(),
            scope.productId(), scope.unitId());
    }

    private int holdStates(Scope scope) {
        return jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_states h
            JOIN pos_internal_stock_hold_candidate_receipts r ON r.hold_id = h.hold_id
            WHERE r.merchant_id = ? AND r.store_id = ?
              AND r.product_id = ? AND r.unit_id = ?
            """, Integer.class, scope.merchantId(), scope.storeId(),
            scope.productId(), scope.unitId());
    }

    private int batches(Pair pair) {
        return jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_batches
            WHERE merchant_id = ? AND store_id = ?
            """, Integer.class, pair.a.merchantId(), pair.a.storeId());
    }

    private InternalStockHoldCandidateBasketAdmission batcher() {
        return new InternalStockHoldCandidateBasketAdmission(dataSource);
    }

    private static List<Line> lines(Pair pair) {
        return List.of(new Line(UUID.randomUUID(), pair.a(), 1),
            new Line(UUID.randomUUID(), pair.b(), 1));
    }

    @Test
    void successfulTwoItemBasketUsesOneAtomicCommitAndTwoV57HoldStates() {
        Pair pair = seed(3, 4);
        var original = lines(pair);
        var result = batcher().place(UUID.randomUUID(), UUID.randomUUID(),
            List.of(original.get(1), original.get(0)));
        assertEquals(Outcome.HELD, result.outcome());
        assertEquals(2, result.lines().size());
        assertEquals(1, balance(pair.a(), "reserved_atoms"));
        assertEquals(1, balance(pair.b(), "reserved_atoms"));
        assertEquals(1, balance(pair.a(), "version"));
        assertEquals(1, balance(pair.b(), "version"));
        assertEquals(1, receipts(pair.a()));
        assertEquals(1, receipts(pair.b()));
        assertEquals(1, holdStates(pair.a()));
        assertEquals(1, holdStates(pair.b()));
        assertEquals(1, batches(pair));
        assertEquals("HELD", jdbc.queryForObject("""
            SELECT outcome FROM pos_internal_stock_hold_candidate_batches
            WHERE batch_id = ?
            """, String.class, result.batchId()));
    }

    @Test
    void oneInsufficientSecondLineRollsBackEveryEarlierStockDebitAndHold() {
        Pair pair = seed(1, 1);
        // Ensure insufficient row is SECOND in the canonical sorted order.
        Scope first = pair.a().productId().compareTo(pair.b().productId()) < 0
            ? pair.a() : pair.b();
        Scope last = first.equals(pair.a()) ? pair.b() : pair.a();
        updateOnHand(last, 0);
        var proposal = lines(pair);
        UUID request = UUID.randomUUID(), batch = UUID.randomUUID();
        var rejected = batcher().place(request, batch, proposal);
        assertEquals(Outcome.INSUFFICIENT, rejected.outcome());
        assertEquals(0, balance(first, "reserved_atoms"));
        assertEquals(0, balance(first, "version"));
        assertEquals(0, balance(last, "reserved_atoms"));
        assertEquals(0, receipts(first));
        assertEquals(0, receipts(last));
        assertEquals(0, holdStates(first));
        assertEquals(0, holdStates(last));
        assertEquals(1, batches(pair));

        // Later proposed restock may NOT turn the old denied request into HELD.
        updateOnHand(last, 1);
        assertEquals(rejected, new InternalStockHoldCandidateBasketAdmission(dataSource)
            .place(request, batch, List.of(proposal.get(1), proposal.get(0))));
        assertEquals(0, balance(first, "reserved_atoms"));
        assertEquals(0, balance(last, "reserved_atoms"));
        assertEquals(Outcome.HELD, batcher().place(
            UUID.randomUUID(), UUID.randomUUID(), lines(pair)).outcome());
    }

    @Test
    void twoCashiersReverseLineOrderCannotDeadlockOrBothGetLastItem()
            throws Exception {
        Pair pair = seed(1, 1);
        var first = lines(pair);
        var second = lines(pair);
        var pool = Executors.newFixedThreadPool(2);
        var gate = new CountDownLatch(1);
        try {
            var a = pool.submit(() -> {
                gate.await();
                return batcher().place(UUID.randomUUID(), UUID.randomUUID(), first).outcome();
            });
            var b = pool.submit(() -> {
                gate.await();
                return new InternalStockHoldCandidateBasketAdmission(dataSource)
                    .place(UUID.randomUUID(), UUID.randomUUID(),
                        List.of(second.get(1), second.get(0))).outcome();
            });
            gate.countDown();
            var x = a.get(30, TimeUnit.SECONDS);
            var y = b.get(30, TimeUnit.SECONDS);
            assertNotEquals(x, y);
            assertTrue(x == Outcome.HELD || y == Outcome.HELD);
            assertTrue(x == Outcome.INSUFFICIENT || y == Outcome.INSUFFICIENT);
            assertEquals(1, balance(pair.a(), "reserved_atoms"));
            assertEquals(1, balance(pair.b(), "reserved_atoms"));
            assertEquals(1, balance(pair.a(), "version"));
            assertEquals(1, balance(pair.b(), "version"));
            assertEquals(1, receipts(pair.a()));
            assertEquals(1, receipts(pair.b()));
            assertEquals(2, batches(pair));
        } finally {
            gate.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void simultaneousIdenticalRequestAndBatchIdsReplayOneOutcomeAcrossConnections()
            throws Exception {
        Pair pair = seed(1, 1);
        UUID request = UUID.randomUUID(), batch = UUID.randomUUID();
        var data = lines(pair);
        var pool = Executors.newFixedThreadPool(2);
        var gate = new CountDownLatch(1);
        try {
            var a = pool.submit(() -> {
                gate.await();
                return batcher().place(request, batch, data);
            });
            var b = pool.submit(() -> {
                gate.await();
                return batcher().place(request, batch,
                    List.of(data.get(1), data.get(0)));
            });
            gate.countDown();
            var original = a.get(30, TimeUnit.SECONDS);
            var same = b.get(30, TimeUnit.SECONDS);
            assertEquals(Outcome.HELD, original.outcome());
            assertEquals(original, same);
            assertEquals(original, new InternalStockHoldCandidateBasketAdmission(dataSource)
                .place(request, batch, data));
            assertEquals(1, balance(pair.a(), "reserved_atoms"));
            assertEquals(1, balance(pair.b(), "reserved_atoms"));
            assertEquals(1, batches(pair));
            assertEquals(1, receipts(pair.a()));
            assertEquals(1, receipts(pair.b()));
        } finally {
            gate.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void originalRequestInputAndBatchIdentityAreImmutableAcrossRetries() {
        Pair pair = seed(4, 4);
        var data = lines(pair);
        UUID request = UUID.randomUUID(), batch = UUID.randomUUID();
        assertEquals(Outcome.HELD, batcher().place(request, batch, data).outcome());
        assertThrows(IllegalArgumentException.class, () -> batcher().place(
            request, UUID.randomUUID(), data));
        assertThrows(IllegalArgumentException.class, () -> batcher().place(
            request, batch, List.of(
                new Line(data.get(0).holdId(), pair.a(), 2), data.get(1))));
        assertThrows(IllegalArgumentException.class, () -> batcher().place(
            request, batch, List.of(
                new Line(UUID.randomUUID(), pair.a(), 1), data.get(1))));
        assertThrows(IllegalArgumentException.class, () -> batcher().place(
            UUID.randomUUID(), batch, data));
        assertEquals(1, balance(pair.a(), "reserved_atoms"));
        assertEquals(1, balance(pair.b(), "reserved_atoms"));
        assertEquals(1, batches(pair));
    }

    @Test
    void invalidStoreDuplicateScopeDuplicateHoldAndMalformedInputsFailBeforeWrites() {
        Pair pair = seed(2, 2);
        Pair foreign = seed(4, 4);
        var data = lines(pair);
        assertThrows(IllegalArgumentException.class, () -> batcher().place(
            UUID.randomUUID(), UUID.randomUUID(),
            List.of(data.get(0), new Line(UUID.randomUUID(), foreign.a(), 1))));
        assertThrows(IllegalArgumentException.class, () -> batcher().place(
            UUID.randomUUID(), UUID.randomUUID(),
            List.of(data.get(0), new Line(UUID.randomUUID(), pair.a(), 1))));
        assertThrows(IllegalArgumentException.class, () -> batcher().place(
            UUID.randomUUID(), UUID.randomUUID(),
            List.of(data.get(0), new Line(data.get(0).holdId(), pair.b(), 1))));
        assertThrows(IllegalArgumentException.class, () -> batcher().place(
            UUID.randomUUID(), UUID.randomUUID(), List.of()));
        assertThrows(NullPointerException.class, () -> batcher().place(
            null, UUID.randomUUID(), data));
        assertThrows(NullPointerException.class, () -> batcher().place(
            UUID.randomUUID(), null, data));
        assertThrows(NullPointerException.class, () -> batcher().place(
            UUID.randomUUID(), UUID.randomUUID(), null));
        assertThrows(IllegalArgumentException.class, () -> new Line(
            UUID.randomUUID(), pair.a(), 0));
        assertThrows(IllegalArgumentException.class, () -> new Line(
            UUID.randomUUID(), pair.a(), -1));
        assertThrows(IllegalArgumentException.class, () -> new Line(
            UUID.randomUUID(), pair.a(), 1000000000001L));
        var tooMany = new java.util.ArrayList<Line>();
        for (int k = 0; k < 17; k++) {
            tooMany.add(new Line(UUID.randomUUID(), pair.a(), 1));
        }
        assertThrows(IllegalArgumentException.class, () -> batcher().place(
            UUID.randomUUID(), UUID.randomUUID(), tooMany));
        assertEquals(0, batches(pair));
        assertEquals(0, batches(foreign));
        assertEquals(0, receipts(pair.a()));
        assertEquals(0, receipts(pair.b()));
    }

    @org.junit.jupiter.api.RepeatedTest(24)
    void singleItemAdmissionAndMultiLineBasketCannotBothClaimLastAtom()
            throws Exception {
        Pair pair = seed(1, 1);
        var lines = lines(pair);
        var pool = Executors.newFixedThreadPool(2);
        var gate = new CountDownLatch(1);
        try {
            var batch = pool.submit(() -> {
                gate.await();
                return batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines)
                    .outcome();
            });
            var single = pool.submit(() -> {
                gate.await();
                return new InternalStockHoldCandidateAdmission(dataSource).place(
                    UUID.randomUUID(), UUID.randomUUID(), pair.a(), 1).outcome();
            });
            gate.countDown();
            var x = batch.get(30, TimeUnit.SECONDS);
            var y = single.get(30, TimeUnit.SECONDS);
            assertOverlapOutcome(pair, x, y);
        } finally {
            gate.countDown();
            pool.shutdownNow();
        }
    }

    private int receiptsWithOutcome(Scope scope, String outcome) {
        return jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_receipts
            WHERE merchant_id = ? AND store_id = ? AND product_id = ?
              AND unit_id = ? AND outcome = ?
            """, Integer.class, scope.merchantId(), scope.storeId(),
            scope.productId(), scope.unitId(), outcome);
    }

    private void assertOverlapOutcome(Pair pair, Outcome basket,
            InternalStockHoldCandidateAdmission.Outcome single) {
        boolean basketHeld = basket == Outcome.HELD;
        assertNotEquals(basketHeld, single == InternalStockHoldCandidateAdmission.Outcome.HELD);
        assertEquals(1, balance(pair.a(), "reserved_atoms"));
        assertEquals(basketHeld ? 1 : 0, balance(pair.b(), "reserved_atoms"));
        assertEquals(1, receiptsWithOutcome(pair.a(), "HELD"));
        assertEquals(basketHeld ? 1 : 0, receiptsWithOutcome(pair.a(), "INSUFFICIENT"));
        // A single-item denial is an immutable replay receipt, NOT stock held.
        // Conversely a denied basket rolls back every V56 candidate line receipt.
        assertEquals(basketHeld ? 2 : 1, receipts(pair.a()));
        assertEquals(1, holdStates(pair.a()));
        assertEquals(basketHeld ? 1 : 0, receiptsWithOutcome(pair.b(), "HELD"));
        assertEquals(0, receiptsWithOutcome(pair.b(), "INSUFFICIENT"));
        assertEquals(basketHeld ? 1 : 0, receipts(pair.b()));
        assertEquals(basketHeld ? 1 : 0, holdStates(pair.b()));
        assertEquals(1, batches(pair));
    }

    @Test
    void eitherOverlapWinnerKeepsItsHoldAndBothRequestFingerprintsReplay() {
        for (boolean basketFirst : new boolean[]{true, false}) {
            Pair pair = seed(1, 1);
            var basketRequest = UUID.randomUUID();
            var batchId = UUID.randomUUID();
            var singleRequest = UUID.randomUUID();
            var singleHold = UUID.randomUUID();
            var basket = batcher();
            var single = new InternalStockHoldCandidateAdmission(dataSource);
            var requested = lines(pair);
            InternalStockHoldCandidateBasketAdmission.Receipt basketReceipt;
            InternalStockHoldCandidateAdmission.Receipt singleReceipt;
            if (basketFirst) {
                basketReceipt = basket.place(basketRequest, batchId, requested);
                singleReceipt = single.place(singleRequest, singleHold, pair.a(), 1);
                assertEquals(Outcome.HELD, basketReceipt.outcome());
                assertEquals(InternalStockHoldCandidateAdmission.Outcome.INSUFFICIENT,
                    singleReceipt.outcome());
            } else {
                singleReceipt = single.place(singleRequest, singleHold, pair.a(), 1);
                basketReceipt = basket.place(basketRequest, batchId, requested);
                assertEquals(InternalStockHoldCandidateAdmission.Outcome.HELD,
                    singleReceipt.outcome());
                assertEquals(Outcome.INSUFFICIENT, basketReceipt.outcome());
            }
            assertOverlapOutcome(pair, basketReceipt.outcome(), singleReceipt.outcome());
            assertEquals(basketReceipt, basket.place(basketRequest, batchId, requested));
            assertEquals(singleReceipt, single.place(singleRequest, singleHold, pair.a(), 1));
            assertOverlapOutcome(pair, basketReceipt.outcome(), singleReceipt.outcome());
        }
    }

    @Test
    void V58GuardsRejectDirectCompletedBatchForgingAndPostFinalityEdits() {
        Pair pair = seed(2, 2);
        UUID batch = UUID.randomUUID(), request = UUID.randomUUID();
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_batches
              (request_id, batch_id, merchant_id, store_id, line_count, outcome)
            VALUES (?, ?, ?, ?, 2, 'HELD')
            """, request, batch, pair.a().merchantId(), pair.a().storeId()));

        var receipt = batcher().place(request, batch, lines(pair));
        assertEquals(Outcome.HELD, receipt.outcome());
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_batches
            SET outcome='INSUFFICIENT' WHERE request_id=?
            """, request));
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            DELETE FROM pos_internal_stock_hold_candidate_batches WHERE request_id=?
            """, request));
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_batch_lines
            SET requested_atoms=2 WHERE batch_id=?
            """, batch));
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            DELETE FROM pos_internal_stock_hold_candidate_batch_lines WHERE batch_id=?
            """, batch));
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_batch_lines
              (batch_id, line_number, merchant_id, store_id, product_id,
               unit_id, hold_id, admission_request_id, requested_atoms)
            VALUES (?, 3, ?, ?, ?, ?, ?, ?, 1)
            """, batch, pair.a().merchantId(), pair.a().storeId(),
                pair.a().productId(), pair.a().unitId(),
                UUID.randomUUID(), UUID.randomUUID()));
        assertEquals(1, balance(pair.a(), "reserved_atoms"));
        assertEquals(1, balance(pair.b(), "reserved_atoms"));
        assertEquals(1, batches(pair));
    }

    @Test
    void knownProductWithoutSyntheticScopedBalanceIsDeniedNotInventedStock() {
        Pair pair = seed(2, 2);
        jdbc.update("""
            DELETE FROM pos_internal_stock_hold_candidate_balances
            WHERE merchant_id=? AND store_id=? AND product_id=? AND unit_id=?
            """, pair.b().merchantId(), pair.b().storeId(),
                pair.b().productId(), pair.b().unitId());
        UUID request = UUID.randomUUID(), batch = UUID.randomUUID();
        var inputs = lines(pair);
        var result = batcher().place(request, batch, inputs);
        assertEquals(Outcome.INSUFFICIENT, result.outcome());
        assertEquals(0, balance(pair.a(), "reserved_atoms"));
        assertEquals(0, receipts(pair.a()));
        assertEquals(0, receipts(pair.b()));
        assertEquals(1, batches(pair));

        // Even if synthetic stock arrives later, the SAME request remains
        // durably denied. A fresh request is needed; never replay as HELD.
        putBalance(pair.b(), 2);
        assertEquals(result, new InternalStockHoldCandidateBasketAdmission(dataSource)
            .place(request, batch, List.of(inputs.get(1), inputs.get(0))));
        assertEquals(0, balance(pair.a(), "reserved_atoms"));
        assertEquals(0, balance(pair.b(), "reserved_atoms"));
        assertEquals(Outcome.HELD, batcher().place(
            UUID.randomUUID(), UUID.randomUUID(), lines(pair)).outcome());
    }
    @Test
    void explicitWholeBasketReleaseIsAtomicAndIdempotentAcrossRestart() {
        Pair pair = seed(3, 4);
        var admitted = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(pair));
        assertEquals(Outcome.HELD, admitted.outcome());
        var releaser = new com.fac.pos.inventory.model.InternalStockHoldCandidateBasketRelease(dataSource);
        UUID releaseRequest = UUID.randomUUID();
        var first = releaser.release(releaseRequest, admitted.batchId(), pair.a().merchantId(), pair.a().storeId());
        assertEquals(2, first.lineCount());
        assertEquals(first,
            new com.fac.pos.inventory.model.InternalStockHoldCandidateBasketRelease(dataSource)
                .release(releaseRequest, admitted.batchId(), pair.a().merchantId(), pair.a().storeId()));
        assertEquals(0, balance(pair.a(), "reserved_atoms"));
        assertEquals(0, balance(pair.b(), "reserved_atoms"));
        assertEquals(3, balance(pair.a(), "on_hand_atoms"));
        assertEquals(4, balance(pair.b(), "on_hand_atoms"));
        assertEquals(2, balance(pair.a(), "version"));
        assertEquals(2, balance(pair.b(), "version"));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_release_lines
            WHERE request_id=?
            """, Integer.class, releaseRequest));
        assertThrows(IllegalArgumentException.class, () -> releaser.release(
            UUID.randomUUID(), admitted.batchId(), pair.a().merchantId(), pair.a().storeId()));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_settlements
            WHERE action='RELEASE' AND outcome='APPLIED'
              AND hold_id IN (
                SELECT hold_id FROM pos_internal_stock_hold_candidate_batch_lines
                WHERE batch_id=?
              )
            """, Integer.class, admitted.batchId()));
    }

    @Test
    void priorPartialSettlementRejectsWholeBasketWithoutAnyPartialRelease() {
        Pair pair = seed(3, 3);
        var admitted = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(pair));
        // Settle the SECOND canonical line first. The release will attempt the
        // first, then fail on the second, requiring transaction rollback.
        var last = admitted.lines().get(1);
        new com.fac.pos.inventory.model.InternalStockHoldCandidateSettlement(dataSource)
            .apply(UUID.randomUUID(), last.holdId(), last.scope(), 0,
                com.fac.pos.inventory.model.InternalStockHoldCandidateSettlement.Action.FULFILL, 1);
        UUID releaseRequest = UUID.randomUUID();
        var releaser = new com.fac.pos.inventory.model.InternalStockHoldCandidateBasketRelease(dataSource);
        assertThrows(IllegalArgumentException.class, () ->
            releaser.release(releaseRequest, admitted.batchId(), pair.a().merchantId(), pair.a().storeId()));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_releases
            WHERE request_id=?
            """, Integer.class, releaseRequest));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_release_lines
            WHERE request_id=?
            """, Integer.class, releaseRequest));
        var first = admitted.lines().get(0);
        assertEquals(1, jdbc.queryForObject("""
            SELECT remaining_atoms FROM pos_internal_stock_hold_candidate_states
            WHERE hold_id=?
            """, Integer.class, first.holdId()));
        assertEquals(0, jdbc.queryForObject("""
            SELECT released_atoms FROM pos_internal_stock_hold_candidate_states
            WHERE hold_id=?
            """, Integer.class, first.holdId()));
        assertEquals(0, jdbc.queryForObject("""
            SELECT remaining_atoms FROM pos_internal_stock_hold_candidate_states
            WHERE hold_id=?
            """, Integer.class, last.holdId()));
        assertEquals(1, balance(first.scope(), "reserved_atoms"));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_settlements
            WHERE hold_id=? AND action='RELEASE'
            """, Integer.class, first.holdId()));
    }

    @Test
    void directForgedCandidateBatchReleaseCannotBypassSqlFinality() {
        Pair pair = seed(2, 2);
        var admitted = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(pair));
        UUID releaseRequest = UUID.randomUUID();
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_batch_releases
              (request_id,batch_id,line_count,outcome)
            VALUES (?,?,2,'RELEASED')
            """, releaseRequest, admitted.batchId()));
        jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_batch_releases
              (request_id,batch_id,line_count)
            VALUES (?,?,2)
            """, releaseRequest, admitted.batchId());
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_batch_releases
            SET outcome='RELEASED' WHERE request_id=?
            """, releaseRequest));
        // Never turn a hand-created PENDING placeholder into released stock.
        assertEquals(1, balance(pair.a(), "reserved_atoms"));
        assertEquals(1, balance(pair.b(), "reserved_atoms"));
    }

    @Test
    void candidateReleaseRequiresExactMerchantAndStoreBeforeWriteAndReplay() {
        Pair pair = seed(3, 4), foreign = seed(2, 2);
        var admitted = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(pair));
        var other = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(foreign));
        var releaser = new com.fac.pos.inventory.model.InternalStockHoldCandidateBasketRelease(dataSource);
        UUID request = UUID.randomUUID();
        UUID merchant = pair.a().merchantId(), store = pair.a().storeId();
        assertThrows(IllegalArgumentException.class, () -> releaser.release(
            request, admitted.batchId(), foreign.a().merchantId(), store));
        assertThrows(IllegalArgumentException.class, () -> releaser.release(
            request, admitted.batchId(), merchant, foreign.a().storeId()));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_releases
            WHERE request_id=?
            """, Integer.class, request));
        assertEquals(1, balance(pair.a(), "reserved_atoms"));
        assertEquals(1, balance(pair.b(), "reserved_atoms"));
        var result = releaser.release(request, admitted.batchId(), merchant, store);
        assertEquals(merchant, result.merchantId());
        assertEquals(store, result.storeId());
        assertEquals(result, releaser.release(request, admitted.batchId(), merchant, store));
        assertThrows(IllegalArgumentException.class, () -> releaser.release(
            request, admitted.batchId(), merchant, foreign.a().storeId()));
        assertThrows(IllegalArgumentException.class, () -> releaser.release(
            request, other.batchId(), foreign.a().merchantId(), foreign.a().storeId()));
        assertEquals(1, balance(foreign.a(), "reserved_atoms"));
        assertEquals(1, balance(foreign.b(), "reserved_atoms"));
        assertEquals(0, balance(pair.a(), "reserved_atoms"));
        assertEquals(0, balance(pair.b(), "reserved_atoms"));
    }

    @Test
    void concurrentIdenticalBasketReleaseReplaysExactlyOnce() throws Exception {
        Pair pair = seed(3, 4);
        var admitted = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(pair));
        UUID request = UUID.randomUUID();
        var gate = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<com.fac.pos.inventory.model.InternalStockHoldCandidateBasketRelease.Released> call = () -> {
                gate.await();
                return new com.fac.pos.inventory.model.InternalStockHoldCandidateBasketRelease(dataSource)
                    .release(request, admitted.batchId(), pair.a().merchantId(), pair.a().storeId());
            };
            var a = pool.submit(call);
            var b = pool.submit(call);
            gate.countDown();
            assertEquals(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS));
            assertEquals(0, balance(pair.a(), "reserved_atoms"));
            assertEquals(0, balance(pair.b(), "reserved_atoms"));
            assertEquals(2, balance(pair.a(), "version"));
            assertEquals(2, balance(pair.b(), "version"));
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_releases
                WHERE batch_id=? AND outcome='RELEASED'
                """, Integer.class, admitted.batchId()));
            assertEquals(2, jdbc.queryForObject("""
                SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_release_lines
                WHERE request_id=?
                """, Integer.class, request));
        } finally {
            gate.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void distinctConcurrentBasketReleaseRequestsCannotBothWin() throws Exception {
        Pair pair = seed(3, 4);
        var admitted = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(pair));
        var gate = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Boolean> call = () -> {
                gate.await();
                try {
                    new com.fac.pos.inventory.model.InternalStockHoldCandidateBasketRelease(dataSource)
                        .release(UUID.randomUUID(), admitted.batchId(),
                            pair.a().merchantId(), pair.a().storeId());
                    return true;
                } catch (IllegalArgumentException denied) {
                    return false;
                }
            };
            var a = pool.submit(call);
            var b = pool.submit(call);
            gate.countDown();
            assertNotEquals(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS));
            assertEquals(0, balance(pair.a(), "reserved_atoms"));
            assertEquals(0, balance(pair.b(), "reserved_atoms"));
            assertEquals(2, balance(pair.a(), "version"));
            assertEquals(2, balance(pair.b(), "version"));
            assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_releases
                WHERE batch_id=? AND outcome='RELEASED'
                """, Integer.class, admitted.batchId()));
        } finally {
            gate.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void wholeBasketReleaseRacingSecondLineFulfillmentCannotPartiallyRelease() throws Exception {
        Pair pair = seed(3, 3);
        var admitted = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(pair));
        var first = admitted.lines().get(0);
        var last = admitted.lines().get(1);
        var gate = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        UUID releaseRequest = UUID.randomUUID();
        try {
            var release = pool.submit(() -> {
                gate.await();
                try {
                    new com.fac.pos.inventory.model.InternalStockHoldCandidateBasketRelease(dataSource)
                        .release(releaseRequest, admitted.batchId(), pair.a().merchantId(), pair.a().storeId());
                    return true;
                } catch (IllegalArgumentException denied) {
                    return false;
                }
            });
            var fulfill = pool.submit(() -> {
                gate.await();
                try {
                    new com.fac.pos.inventory.model.InternalStockHoldCandidateSettlement(dataSource)
                        .apply(UUID.randomUUID(), last.holdId(), last.scope(), 0,
                            com.fac.pos.inventory.model.InternalStockHoldCandidateSettlement.Action.FULFILL, 1);
                    return true;
                } catch (IllegalArgumentException denied) {
                    return false;
                }
            });
            gate.countDown();
            boolean released = release.get(30, TimeUnit.SECONDS);
            boolean fulfilled = fulfill.get(30, TimeUnit.SECONDS);
            assertNotEquals(released, fulfilled);
            assertEquals(released ? 0 : 1, balance(first.scope(), "reserved_atoms"));
            assertEquals(0, balance(last.scope(), "reserved_atoms"));
            assertEquals(3, balance(first.scope(), "on_hand_atoms"));
            assertEquals(released ? 3 : 2, balance(last.scope(), "on_hand_atoms"));
            assertEquals(released ? 2 : 1, balance(first.scope(), "version"));
            assertEquals(2, balance(last.scope(), "version"));
            assertEquals(released ? 1 : 0, jdbc.queryForObject("""
                SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_releases
                WHERE request_id=? AND outcome='RELEASED'
                """, Integer.class, releaseRequest));
            assertEquals(released ? 2 : 0, jdbc.queryForObject("""
                SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_release_lines
                WHERE request_id=?
                """, Integer.class, releaseRequest));
        } finally {
            gate.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void entireBasketFulfillmentIsAtomicAndReplaysAcrossRestartWithoutDoubleDecrement() {
        Pair pair = seed(3, 4), other = seed(5, 6);
        var admitted = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(pair));
        var otherBatch = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(other));
        var settle = new InternalStockHoldCandidateBasketSettlement(dataSource);
        UUID request = UUID.randomUUID(), merchant = pair.a().merchantId(), store = pair.a().storeId();
        assertThrows(IllegalArgumentException.class, () -> settle.settle(
            request, admitted.batchId(), merchant, other.a().storeId(), Action.FULFILL));
        var fulfilled = settle.settle(request, admitted.batchId(), merchant, store, Action.FULFILL);
        assertEquals(Action.FULFILL, fulfilled.action());
        assertEquals(2, fulfilled.lineCount());
        assertEquals(fulfilled, new InternalStockHoldCandidateBasketSettlement(dataSource)
            .settle(request, admitted.batchId(), merchant, store, Action.FULFILL));
        assertThrows(IllegalArgumentException.class, () -> settle.settle(
            request, admitted.batchId(), merchant, store, Action.RELEASE));
        assertThrows(IllegalArgumentException.class, () -> settle.settle(
            UUID.randomUUID(), admitted.batchId(), merchant, store, Action.RELEASE));
        assertThrows(IllegalArgumentException.class, () -> settle.settle(
            request, otherBatch.batchId(), other.a().merchantId(), other.a().storeId(), Action.FULFILL));
        assertEquals(0, balance(pair.a(), "reserved_atoms"));
        assertEquals(0, balance(pair.b(), "reserved_atoms"));
        assertEquals(2, balance(pair.a(), "on_hand_atoms"));
        assertEquals(3, balance(pair.b(), "on_hand_atoms"));
        assertEquals(2, balance(pair.a(), "version"));
        assertEquals(2, balance(pair.b(), "version"));
        assertEquals(1, balance(other.a(), "reserved_atoms"));
        assertEquals(1, balance(other.b(), "reserved_atoms"));
        assertEquals(5, balance(other.a(), "on_hand_atoms"));
        assertEquals(6, balance(other.b(), "on_hand_atoms"));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_releases
            WHERE request_id=? AND action='FULFILL' AND outcome='FULFILLED'
            """, Integer.class, request));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_release_lines l
            JOIN pos_internal_stock_hold_candidate_settlements s ON s.request_id=l.settlement_request_id
            JOIN pos_internal_stock_hold_candidate_states h ON h.hold_id=l.hold_id
            WHERE l.request_id=? AND s.action='FULFILL' AND s.outcome='APPLIED'
              AND h.remaining_atoms=0 AND h.fulfilled_atoms=h.original_atoms
              AND h.released_atoms=0 AND h.hold_version=1
            """, Integer.class, request));
    }

    @Test
    void concurrentWholeBasketReleaseAndFulfillHaveExactlyOneWinner() throws Exception {
        Pair pair = seed(3, 4);
        var admitted = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(pair));
        UUID request = UUID.randomUUID(), merchant = pair.a().merchantId(), store = pair.a().storeId();
        var gate = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var release = pool.submit(() -> {
                gate.await();
                try {
                    new InternalStockHoldCandidateBasketSettlement(dataSource)
                        .settle(request, admitted.batchId(), merchant, store, Action.RELEASE);
                    return true;
                } catch (IllegalArgumentException denied) { return false; }
            });
            var fulfill = pool.submit(() -> {
                gate.await();
                try {
                    new InternalStockHoldCandidateBasketSettlement(dataSource)
                        .settle(request, admitted.batchId(), merchant, store, Action.FULFILL);
                    return true;
                } catch (IllegalArgumentException denied) { return false; }
            });
            gate.countDown();
            boolean released = release.get(30, TimeUnit.SECONDS);
            boolean fulfilled = fulfill.get(30, TimeUnit.SECONDS);
            assertNotEquals(released, fulfilled);
            assertEquals(0, balance(pair.a(), "reserved_atoms"));
            assertEquals(0, balance(pair.b(), "reserved_atoms"));
            assertEquals(fulfilled ? 2 : 3, balance(pair.a(), "on_hand_atoms"));
            assertEquals(fulfilled ? 3 : 4, balance(pair.b(), "on_hand_atoms"));
            assertEquals(2, balance(pair.a(), "version"));
            assertEquals(2, balance(pair.b(), "version"));
            assertEquals(fulfilled ? "FULFILLED" : "RELEASED", jdbc.queryForObject("""
                SELECT outcome FROM pos_internal_stock_hold_candidate_batch_releases
                WHERE batch_id=?
                """, String.class, admitted.batchId()));
            assertEquals(2, jdbc.queryForObject("""
                SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_release_lines
                WHERE request_id=?
                """, Integer.class, request));
        } finally {
            gate.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void staleSecondLineRollsBackEarlierFulfillmentAndPreservesUnrelatedBalance() {
        Pair pair = seed(3, 4);
        var admitted = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(pair));
        var first = admitted.lines().get(0);
        var last = admitted.lines().get(1);
        new InternalStockHoldCandidateSettlement(dataSource).apply(
            UUID.randomUUID(), last.holdId(), last.scope(), 0, Action.RELEASE, 1);
        long firstOnHand = balance(first.scope(), "on_hand_atoms");
        long lastOnHand = balance(last.scope(), "on_hand_atoms");
        UUID request = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () ->
            new InternalStockHoldCandidateBasketSettlement(dataSource).settle(
                request, admitted.batchId(), pair.a().merchantId(), pair.a().storeId(), Action.FULFILL));
        assertEquals(firstOnHand, balance(first.scope(), "on_hand_atoms"));
        assertEquals(lastOnHand, balance(last.scope(), "on_hand_atoms"));
        assertEquals(1, balance(first.scope(), "reserved_atoms"));
        assertEquals(0, balance(last.scope(), "reserved_atoms"));
        assertEquals(1, balance(first.scope(), "version"));
        assertEquals(2, balance(last.scope(), "version"));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_releases WHERE request_id=?
            """, Integer.class, request));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_batch_release_lines WHERE request_id=?
            """, Integer.class, request));
        assertEquals(0, jdbc.queryForObject("""
            SELECT count(*) FROM pos_internal_stock_hold_candidate_settlements
            WHERE hold_id=? AND action='FULFILL'
            """, Integer.class, first.holdId()));
    }

    @Test
    void v60RejectsWrongActionOutcomeAndReleaseEvidenceMasqueradingAsFulfillment() {
        Pair pair = seed(3, 4);
        var admitted = batcher().place(UUID.randomUUID(), UUID.randomUUID(), lines(pair));
        UUID request = UUID.randomUUID();
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_batch_releases
              (request_id,batch_id,line_count,action,outcome)
            VALUES (?,?,2,'FULFILL','FULFILLED')
            """, request, admitted.batchId()));
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_batch_releases
              (request_id,batch_id,line_count,action)
            VALUES (?,?,2,'UNKNOWN')
            """, request, admitted.batchId()));
        jdbc.update("""
            INSERT INTO pos_internal_stock_hold_candidate_batch_releases
              (request_id,batch_id,line_count,action) VALUES (?,?,2,'FULFILL')
            """, request, admitted.batchId());
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_batch_releases
            SET action='RELEASE',outcome='RELEASED' WHERE request_id=?
            """, request));
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_batch_releases
            SET outcome='RELEASED' WHERE request_id=?
            """, request));
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_batch_releases
            SET outcome='FULFILLED' WHERE request_id=?
            """, request));
        int number=0;
        for (var line : admitted.lines()) {
            UUID event=UUID.randomUUID();
            new InternalStockHoldCandidateSettlement(dataSource).apply(
                event, line.holdId(), line.scope(), 0, Action.RELEASE, 1);
            jdbc.update("""
                INSERT INTO pos_internal_stock_hold_candidate_batch_release_lines
                  (request_id,line_number,hold_id,settlement_request_id) VALUES (?,?,?,?)
                """, request, ++number, line.holdId(), event);
        }
        assertThrows(DataAccessException.class, () -> jdbc.update("""
            UPDATE pos_internal_stock_hold_candidate_batch_releases
            SET outcome='FULFILLED' WHERE request_id=?
            """, request));
        assertEquals("PENDING", jdbc.queryForObject("""
            SELECT outcome FROM pos_internal_stock_hold_candidate_batch_releases WHERE request_id=?
            """, String.class, request));
        assertEquals(3, balance(pair.a(), "on_hand_atoms"));
        assertEquals(4, balance(pair.b(), "on_hand_atoms"));
    }

}
