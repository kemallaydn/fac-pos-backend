package com.fac.pos.inventory.model;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.inventory.model.StockMovementArithmetic.Kind;
import com.fac.pos.inventory.model.StockMovementArithmetic.Scope;
import com.fac.pos.inventory.model.StockMovementArithmetic.State;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StockMovementArithmeticTest {
    private final Scope scope = new Scope(UUID.randomUUID(), UUID.randomUUID(),
        UUID.randomUUID(), UUID.randomUUID());

    private State start(long onHand, long reserved) {
        return new State(scope, onHand, reserved);
    }

    @Test void receiveReserveReleasePreserveExactIntegerConservation() {
        var zero = start(0, 0);
        var received = StockMovementArithmetic.simulate(zero, scope, Kind.RECEIVE, 100);
        assertEquals(100L, received.availableAtoms());
        var held = StockMovementArithmetic.simulate(received, scope, Kind.RESERVE, 40);
        assertEquals(100L, held.onHandAtoms());
        assertEquals(40L, held.reservedAtoms());
        assertEquals(60L, held.availableAtoms());
        var released = StockMovementArithmetic.simulate(held, scope, Kind.RELEASE, 40);
        assertEquals(received, released);
        assertEquals(zero, StockMovementArithmetic.simulate(released, scope, Kind.DISPATCH, 100));
    }

    @Test void reservedFulfillmentDecreasesBothOnHandAndReservedExactlyOnce() {
        var before = start(100, 70);
        var after = StockMovementArithmetic.simulate(before, scope, Kind.FULFILL_RESERVED, 50);
        assertEquals(50L, after.onHandAtoms());
        assertEquals(20L, after.reservedAtoms());
        assertEquals(30L, after.availableAtoms());
        assertEquals(0L, StockMovementArithmetic.simulate(after, scope,
            Kind.FULFILL_RESERVED, 20).reservedAtoms());
    }

    @Test void cannotDispatchReservedQuantityOrReserveBeyondAvailable() {
        var before = start(100, 80);
        assertThrows(IllegalArgumentException.class,
            () -> StockMovementArithmetic.simulate(before, scope, Kind.DISPATCH, 21));
        assertThrows(IllegalArgumentException.class,
            () -> StockMovementArithmetic.simulate(before, scope, Kind.RESERVE, 21));
        var dispatched = StockMovementArithmetic.simulate(before, scope, Kind.DISPATCH, 20);
        assertEquals(80L, dispatched.onHandAtoms());
        assertEquals(80L, dispatched.reservedAtoms());
        assertEquals(0L, dispatched.availableAtoms());
        assertEquals(80L, before.reservedAtoms());
    }

    @Test void cannotReleaseOrFulfillMoreThanHeld() {
        var before = start(30, 10);
        for (Kind kind : new Kind[]{Kind.RELEASE, Kind.FULFILL_RESERVED}) {
            assertThrows(IllegalArgumentException.class,
                () -> StockMovementArithmetic.simulate(before, scope, kind, 11));
        }
    }

    @Test void rejectAllCrossScopeDimensionsBeforeAnyMath() {
        var before = start(100, 10);
        for (Scope other : new Scope[]{
            new Scope(UUID.randomUUID(), scope.storeId(), scope.productId(), scope.unitId()),
            new Scope(scope.merchantId(), UUID.randomUUID(), scope.productId(), scope.unitId()),
            new Scope(scope.merchantId(), scope.storeId(), UUID.randomUUID(), scope.unitId()),
            new Scope(scope.merchantId(), scope.storeId(), scope.productId(), UUID.randomUUID())}) {
            assertThrows(IllegalArgumentException.class,
                () -> StockMovementArithmetic.simulate(before, other, Kind.RECEIVE, 1));
        }
    }

    @Test void zeroNegativeAndHugeMovementAreNeverAccepted() {
        var before = start(20, 0);
        for (long quantity : new long[]{0, -1, Long.MIN_VALUE,
                StockMovementArithmetic.MAX_ATOMS + 1, Long.MAX_VALUE}) {
            for (Kind kind : Kind.values()) {
                assertThrows(IllegalArgumentException.class,
                    () -> StockMovementArithmetic.simulate(before, scope, kind, quantity));
            }
        }
    }

    @Test void boundsAndOverflowFailClosedWithoutMutatingInput() {
        var full = start(StockMovementArithmetic.MAX_ATOMS, 0);
        assertThrows(IllegalArgumentException.class,
            () -> StockMovementArithmetic.simulate(full, scope, Kind.RECEIVE, 1));
        assertEquals(StockMovementArithmetic.MAX_ATOMS, full.onHandAtoms());
        assertThrows(IllegalArgumentException.class,
            () -> new State(scope, Long.MAX_VALUE, 0));
        assertThrows(IllegalArgumentException.class,
            () -> new State(scope, 1, 2));
        assertThrows(IllegalArgumentException.class,
            () -> new State(scope, -1, 0));
        assertThrows(IllegalArgumentException.class,
            () -> new State(scope, 1, -1));
    }

    @Test void noTransitionCarriesPriceTaxPaymentOrStockAuthority() {
        assertEquals(2, State.class.getRecordComponents().length - 1);
        assertEquals(4, Scope.class.getRecordComponents().length);
        var simulated = StockMovementArithmetic.simulate(start(10, 0), scope, Kind.RESERVE, 3);
        assertEquals(7L, simulated.availableAtoms());
        assertEquals(10L, simulated.onHandAtoms());
    }
}
