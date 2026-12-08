package com.fac.pos.inventory.model;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.inventory.model.StockMovementArithmetic.Kind;
import com.fac.pos.inventory.model.StockMovementArithmetic.Scope;
import com.fac.pos.inventory.model.StockMovementArithmetic.State;
import com.fac.pos.inventory.model.StockMovementReplay.Event;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StockMovementReplayTest {
    private final Scope scope = new Scope(UUID.randomUUID(), UUID.randomUUID(),
        UUID.randomUUID(), UUID.randomUUID());

    private Event event(long version, Kind kind, long atoms) {
        return new Event(UUID.randomUUID(), scope, version, kind, atoms);
    }

    @Test void validOrderedReplayConservesHeldAndAvailableAtoms() {
        var initial = new State(scope, 0, 0);
        var events = List.of(
            event(0, Kind.RECEIVE, 100),
            event(1, Kind.RESERVE, 60),
            event(2, Kind.DISPATCH, 20),
            event(3, Kind.FULFILL_RESERVED, 45),
            event(4, Kind.RELEASE, 15));
        var result = StockMovementReplay.evaluate(initial, 0, events);
        assertEquals(5L, result.version());
        assertEquals(5, result.appliedCount());
        assertEquals(35L, result.state().onHandAtoms());
        assertEquals(0L, result.state().reservedAtoms());
        assertEquals(35L, result.state().availableAtoms());
        assertEquals(new State(scope, 0, 0), initial);
    }

    @Test void emptyStreamRetainsExactStartingVersionAndState() {
        var initial = new State(scope, 12, 4);
        var result = StockMovementReplay.evaluate(initial, 42, List.of());
        assertEquals(initial, result.state());
        assertEquals(42, result.version());
        assertEquals(0, result.appliedCount());
    }

    @Test void duplicateUuidRejectsEvenIdenticalReplayWithNoResult() {
        var original = event(0, Kind.RECEIVE, 10);
        var replay = new Event(original.requestId(), scope, 1, Kind.RECEIVE, 10);
        assertThrows(IllegalArgumentException.class,
            () -> StockMovementReplay.evaluate(new State(scope, 0, 0), 0,
                List.of(original, replay)));
        assertThrows(IllegalArgumentException.class,
            () -> StockMovementReplay.evaluate(new State(scope, 0, 0), 0,
                List.of(original, new Event(original.requestId(), scope, 1,
                    Kind.DISPATCH, 1))));
    }

    @Test void staleGapAndOutOfOrderExpectedVersionsFailClosed() {
        var starting = new State(scope, 10, 0);
        for (long wrong : new long[]{0, 2, 10, Long.MAX_VALUE - 2}) {
            assertThrows(IllegalArgumentException.class,
                () -> StockMovementReplay.evaluate(starting, 1,
                    List.of(event(wrong, Kind.DISPATCH, 1))));
        }
        assertThrows(IllegalArgumentException.class,
            () -> StockMovementReplay.evaluate(starting, 0, List.of(
                event(0, Kind.RESERVE, 2), event(0, Kind.RELEASE, 2))));
        assertEquals(10L, starting.onHandAtoms());
    }

    @Test void rejectCrossTenantStoreProductAndUnitEventBeforeTransition() {
        Scope[] foreign = {
            new Scope(UUID.randomUUID(), scope.storeId(), scope.productId(), scope.unitId()),
            new Scope(scope.merchantId(), UUID.randomUUID(), scope.productId(), scope.unitId()),
            new Scope(scope.merchantId(), scope.storeId(), UUID.randomUUID(), scope.unitId()),
            new Scope(scope.merchantId(), scope.storeId(), scope.productId(), UUID.randomUUID())};
        for (Scope wrong : foreign) {
            var event = new Event(UUID.randomUUID(), wrong, 0, Kind.RECEIVE, 5);
            assertThrows(IllegalArgumentException.class,
                () -> StockMovementReplay.evaluate(new State(scope, 0, 0), 0,
                    List.of(event)));
        }
    }

    @Test void laterInvalidMovementNeverReturnsPartialSuccessfulState() {
        var initial = new State(scope, 10, 0);
        var events = List.of(
            event(7, Kind.RESERVE, 8),
            event(8, Kind.DISPATCH, 3));
        assertThrows(IllegalArgumentException.class,
            () -> StockMovementReplay.evaluate(initial, 7, events));
        assertEquals(10L, initial.onHandAtoms());
        assertEquals(0L, initial.reservedAtoms());
    }

    @Test void nullsAndInvalidVersionsFailBeforeReplay() {
        var state = new State(scope, 1, 0);
        assertThrows(NullPointerException.class,
            () -> StockMovementReplay.evaluate(null, 0, List.of()));
        assertThrows(NullPointerException.class,
            () -> StockMovementReplay.evaluate(state, 0, null));
        assertThrows(IllegalArgumentException.class,
            () -> StockMovementReplay.evaluate(state, -1, List.of()));
        assertThrows(IllegalArgumentException.class,
            () -> StockMovementReplay.evaluate(state, Long.MAX_VALUE, List.of()));
        assertThrows(IllegalArgumentException.class,
            () -> new Event(UUID.randomUUID(), scope, -1, Kind.RECEIVE, 1));
        var mutable = new ArrayList<Event>();
        mutable.add(null);
        assertThrows(NullPointerException.class,
            () -> StockMovementReplay.evaluate(state, 0, mutable));
    }

    @Test void versionOverflowNeverWraps() {
        var initial = new State(scope, 0, 0);
        var event = event(Long.MAX_VALUE - 1, Kind.RECEIVE, 1);
        assertThrows(IllegalArgumentException.class,
            () -> StockMovementReplay.evaluate(initial, Long.MAX_VALUE - 1,
                List.of(event)));
    }

    @Test void noPersistenceOrSaleMutationContractExists() {
        assertEquals(5, Event.class.getRecordComponents().length);
        assertEquals(3, StockMovementReplay.Result.class.getRecordComponents().length);
        var initial = new State(scope, 1, 0);
        assertEquals(initial, StockMovementReplay.evaluate(initial, 0, List.of()).state());
    }
    @Test void oversizedUntrustedEventStreamIsRejectedBeforeTraversal() {
        var initial = new State(scope, 0, 0);
        var events = new ArrayList<Event>();
        for (int i = 0; i <= StockMovementReplay.MAX_EVENTS; i++) {
            events.add(null);
        }
        assertThrows(IllegalArgumentException.class,
            () -> StockMovementReplay.evaluate(initial, 0, events));
        assertEquals(0L, initial.onHandAtoms());
    }

    @Test void exactlyAtEventLimitCanBeEvaluatedWithoutOverflow() {
        var initial = new State(scope, 0, 0);
        var events = new ArrayList<Event>();
        for (int i = 0; i < StockMovementReplay.MAX_EVENTS; i++) {
            events.add(event(i, Kind.RECEIVE, 1));
        }
        var result = StockMovementReplay.evaluate(initial, 0, events);
        assertEquals(StockMovementReplay.MAX_EVENTS, result.appliedCount());
        assertEquals(StockMovementReplay.MAX_EVENTS, result.version());
        assertEquals(StockMovementReplay.MAX_EVENTS, result.state().onHandAtoms());
    }

}
