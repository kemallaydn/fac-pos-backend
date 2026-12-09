package com.fac.pos.inventory.model;

import static com.fac.pos.inventory.model.StockHoldCandidateReplay.*;
import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.inventory.model.StockMovementArithmetic.Scope;
import com.fac.pos.inventory.model.StockMovementArithmetic.State;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StockHoldCandidateReplayTest {
    private final Scope scope = new Scope(UUID.randomUUID(), UUID.randomUUID(),
        UUID.randomUUID(), UUID.randomUUID());
    private final UUID holdA = UUID.randomUUID();
    private final UUID holdB = UUID.randomUUID();

    private State opening(long onHand) {
        return new State(scope, onHand, 0);
    }

    private Event event(long version, UUID holdId, Action action, long atoms) {
        return new Event(UUID.randomUUID(), holdId, scope, version, action, atoms);
    }

    @Test
    void interleavedHoldsPartialReleaseAndFulfillmentConserveEveryAtom() {
        State opening = opening(100);
        var events = List.of(
            event(0, holdA, Action.PLACE, 60),
            event(1, holdB, Action.PLACE, 30),
            event(2, holdA, Action.FULFILL, 25),
            event(3, holdB, Action.RELEASE, 10),
            event(4, holdA, Action.RELEASE, 35),
            event(5, holdB, Action.FULFILL, 20));
        var result = StockHoldCandidateReplay.evaluate(opening, 0, events);
        assertEquals(6, result.version());
        assertEquals(6, result.appliedCount());
        assertEquals(55, result.state().onHandAtoms());
        assertEquals(0, result.state().reservedAtoms());
        assertEquals(55, result.state().availableAtoms());
        assertEquals(new Hold(60, 0, 35, 25), result.holds().get(holdA));
        assertEquals(new Hold(30, 0, 10, 20), result.holds().get(holdB));
        assertTrue(result.holds().get(holdA).closed());
        assertTrue(result.holds().get(holdB).closed());
        assertEquals(new State(scope, 100, 0), opening);
        assertThrows(UnsupportedOperationException.class,
            () -> result.holds().put(UUID.randomUUID(), new Hold(1, 1, 0, 0)));
    }

    @Test
    void cannotReleaseAnotherHoldEvenWithEnoughAggregateReservedStock() {
        var stream = List.of(
            event(0, holdA, Action.PLACE, 4),
            event(1, holdB, Action.PLACE, 6),
            event(2, holdA, Action.RELEASE, 5));
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(20), 0, stream));
        assertDoesNotThrow(() -> StockHoldCandidateReplay.evaluate(opening(20), 0,
            List.of(event(0, holdA, Action.PLACE, 4),
                event(1, holdB, Action.PLACE, 6),
                event(2, holdB, Action.RELEASE, 5))));
    }

    @Test
    void cannotFulfillOtherHoldEvenIfAnotherHoldCoversDifference() {
        assertThrows(IllegalArgumentException.class, () ->
            StockHoldCandidateReplay.evaluate(opening(100), 0, List.of(
                event(0, holdA, Action.PLACE, 3),
                event(1, holdB, Action.PLACE, 10),
                event(2, holdA, Action.FULFILL, 4))));
    }

    @Test
    void zeroRemainingHoldRemainsTombstoneAndCannotBeReopenedOrConsumed() {
        var completed = List.of(
            event(0, holdA, Action.PLACE, 5),
            event(1, holdA, Action.RELEASE, 5));
        var result = StockHoldCandidateReplay.evaluate(opening(10), 0, completed);
        assertTrue(result.holds().containsKey(holdA));
        assertEquals(new Hold(5, 0, 5, 0), result.holds().get(holdA));
        var reused = new ArrayList<>(completed);
        reused.add(event(2, holdA, Action.PLACE, 1));
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), 0, reused));
        reused.set(2, event(2, holdA, Action.FULFILL, 1));
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), 0, reused));
        reused.set(2, event(2, holdA, Action.RELEASE, 1));
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), 0, reused));
    }

    @Test
    void repeatedRequestIdCannotPlaceAnotherHoldOrReplayRelease() {
        var first = event(0, holdA, Action.PLACE, 5);
        var reusedForOtherHold = new Event(first.requestId(), holdB, scope, 1,
            Action.PLACE, 3);
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), 0,
                List.of(first, reusedForOtherHold)));
        var release = event(1, holdA, Action.RELEASE, 2);
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), 0, List.of(
                first, release,
                new Event(release.requestId(), holdA, scope, 2, Action.RELEASE, 2))));
    }

    @Test
    void deniesCrossMerchantStoreProductAndUnitEvenWithValidHoldId() {
        Scope[] different = {
            new Scope(UUID.randomUUID(), scope.storeId(), scope.productId(), scope.unitId()),
            new Scope(scope.merchantId(), UUID.randomUUID(), scope.productId(), scope.unitId()),
            new Scope(scope.merchantId(), scope.storeId(), UUID.randomUUID(), scope.unitId()),
            new Scope(scope.merchantId(), scope.storeId(), scope.productId(), UUID.randomUUID())};
        var placed = event(0, holdA, Action.PLACE, 4);
        for (Scope foreign : different) {
            var forged = new Event(UUID.randomUUID(), holdA, foreign, 1, Action.RELEASE, 1);
            assertThrows(IllegalArgumentException.class,
                () -> StockHoldCandidateReplay.evaluate(opening(10), 0,
                    List.of(placed, forged)));
            assertThrows(IllegalArgumentException.class,
                () -> StockHoldCandidateReplay.evaluate(opening(10), 0,
                    List.of(new Event(UUID.randomUUID(), holdA, foreign,
                        0, Action.PLACE, 1))));
        }
    }

    @Test
    void staleGapAndChangedExpectedVersionsAreNotSilentlyRetried() {
        var first = event(12, holdA, Action.PLACE, 7);
        var valid = StockHoldCandidateReplay.evaluate(opening(10), 12, List.of(first));
        assertEquals(13, valid.version());
        assertEquals(7, valid.state().reservedAtoms());
        for (long wrong : new long[]{0, 11, 13, 15}) {
            assertThrows(IllegalArgumentException.class,
                () -> StockHoldCandidateReplay.evaluate(opening(10), 12,
                    List.of(event(wrong, holdA, Action.PLACE, 7))));
        }
        assertThrows(IllegalArgumentException.class, () ->
            StockHoldCandidateReplay.evaluate(opening(10), 12,
                List.of(first, event(12, holdA, Action.RELEASE, 2))));
    }

    @Test
    void rejectsMissingHoldOrAttemptToReserveMoreThanAvailable() {
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), 0,
                List.of(event(0, holdA, Action.RELEASE, 1))));
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), 0,
                List.of(event(0, holdA, Action.FULFILL, 1))));
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), 0,
                List.of(event(0, holdA, Action.PLACE, 11))));
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), 0,
                List.of(event(0, holdA, Action.PLACE, 7),
                    event(1, holdB, Action.PLACE, 4))));
    }

    @Test
    void rejectsOrphanedOpeningReservationRatherThanInventingHolds() {
        var unaccounted = new State(scope, 30, 10);
        assertThrows(IllegalArgumentException.class, () ->
            StockHoldCandidateReplay.evaluate(unaccounted, 0, List.of()));
        assertThrows(IllegalArgumentException.class, () ->
            StockHoldCandidateReplay.evaluate(unaccounted, 0,
                List.of(event(0, holdA, Action.RELEASE, 5))));
    }

    @Test
    void invalidQuantityNullsEventsAndRevisionOverflowFailBeforeResult() {
        for (long invalid : new long[]{-2, -1, 0,
                StockMovementArithmetic.MAX_ATOMS + 1, Long.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class,
                () -> event(0, holdA, Action.PLACE, invalid));
        }
        assertThrows(NullPointerException.class, () ->
            new Event(null, holdA, scope, 0, Action.PLACE, 1));
        assertThrows(NullPointerException.class, () ->
            new Event(UUID.randomUUID(), null, scope, 0, Action.PLACE, 1));
        assertThrows(NullPointerException.class, () ->
            new Event(UUID.randomUUID(), holdA, null, 0, Action.PLACE, 1));
        assertThrows(NullPointerException.class, () ->
            new Event(UUID.randomUUID(), holdA, scope, 0, null, 1));
        assertThrows(IllegalArgumentException.class,
            () -> event(-1, holdA, Action.PLACE, 1));
        assertThrows(IllegalArgumentException.class,
            () -> event(Long.MAX_VALUE, holdA, Action.PLACE, 1));
        assertThrows(NullPointerException.class,
            () -> StockHoldCandidateReplay.evaluate(null, 0, List.of()));
        assertThrows(NullPointerException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), 0, null));
        assertThrows(NullPointerException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), 0,
                Arrays.asList((Event) null)));
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), -1, List.of()));
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), Long.MAX_VALUE, List.of()));
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(10), Long.MAX_VALUE - 1,
                List.of(event(Long.MAX_VALUE - 1, holdA, Action.PLACE, 1))));
    }

    @Test
    void oversizedEventListIsRejectedBeforeTraversingNullEntries() {
        var list = new ArrayList<Event>();
        for (int i = 0; i <= MAX_EVENTS; i++) list.add(null);
        assertThrows(IllegalArgumentException.class,
            () -> StockHoldCandidateReplay.evaluate(opening(0), 0, list));
    }

    @Test
    void canReplayExactlyOneThousandDistinctHoldsWithoutDroppingIdentity() {
        var events = new ArrayList<Event>();
        for (int i = 0; i < MAX_EVENTS; i++) {
            events.add(event(i, UUID.randomUUID(), Action.PLACE, 1));
        }
        var result = StockHoldCandidateReplay.evaluate(opening(MAX_EVENTS), 0, events);
        assertEquals(MAX_EVENTS, result.holds().size());
        assertEquals(MAX_EVENTS, result.state().reservedAtoms());
        assertEquals(0, result.state().availableAtoms());
        assertEquals(MAX_EVENTS, result.appliedCount());
        assertEquals(MAX_EVENTS, result.version());
        events.clear();
        assertEquals(MAX_EVENTS, result.holds().size());
    }

    @Test
    void emptyStreamRetainsOpeningStockWithoutAuthorizingAnyHold() {
        var starting = opening(StockMovementArithmetic.MAX_ATOMS);
        var result = StockHoldCandidateReplay.evaluate(starting, 5, List.of());
        assertEquals(starting, result.state());
        assertEquals(5, result.version());
        assertTrue(result.holds().isEmpty());
        assertEquals(0, result.appliedCount());
    }
}
