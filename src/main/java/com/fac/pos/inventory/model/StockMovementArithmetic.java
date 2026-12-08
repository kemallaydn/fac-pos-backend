package com.fac.pos.inventory.model;

import java.util.Objects;
import java.util.UUID;

/**
 * Pure arithmetic CHARACTERIZATION only, not a stocked inventory ledger.
 * No Spring bean, persistence, approval, reservation or checkout integration.
 * Candidate unit atoms are NOT certified or authoritative quantities.
 */
public final class StockMovementArithmetic {
    public static final long MAX_ATOMS = 1_000_000_000_000L;

    private StockMovementArithmetic() {}

    public enum Kind { RECEIVE, DISPATCH, RESERVE, RELEASE, FULFILL_RESERVED }

    public record Scope(UUID merchantId, UUID storeId, UUID productId, UUID unitId) {
        public Scope {
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(storeId);
            Objects.requireNonNull(productId);
            Objects.requireNonNull(unitId);
        }
    }

    /** Candidate state invariant: 0 <= reserved <= onHand <= MAX_ATOMS. */
    public record State(Scope scope, long onHandAtoms, long reservedAtoms) {
        public State {
            Objects.requireNonNull(scope);
            if (onHandAtoms < 0 || onHandAtoms > MAX_ATOMS ||
                    reservedAtoms < 0 || reservedAtoms > onHandAtoms) {
                throw new IllegalArgumentException("Invalid candidate stock state");
            }
        }

        public long availableAtoms() {
            return onHandAtoms - reservedAtoms;
        }
    }

    /** Exact-scope transition; never an authorization or persisted reservation. */
    public static State simulate(State before, Scope scope, Kind kind, long quantityAtoms) {
        Objects.requireNonNull(before);
        Objects.requireNonNull(scope);
        Objects.requireNonNull(kind);
        if (!before.scope().equals(scope)) {
            throw new IllegalArgumentException("Cross-scope candidate stock transition");
        }
        if (quantityAtoms <= 0 || quantityAtoms > MAX_ATOMS) {
            throw new IllegalArgumentException("Invalid candidate movement atoms");
        }
        long onHand = before.onHandAtoms();
        long reserved = before.reservedAtoms();
        try {
            switch (kind) {
                case RECEIVE -> onHand = Math.addExact(onHand, quantityAtoms);
                case DISPATCH -> {
                    if (quantityAtoms > before.availableAtoms()) {
                        throw new IllegalArgumentException("Insufficient unreserved atoms");
                    }
                    onHand = Math.subtractExact(onHand, quantityAtoms);
                }
                case RESERVE -> {
                    if (quantityAtoms > before.availableAtoms()) {
                        throw new IllegalArgumentException("Insufficient unreserved atoms");
                    }
                    reserved = Math.addExact(reserved, quantityAtoms);
                }
                case RELEASE -> {
                    if (quantityAtoms > reserved) {
                        throw new IllegalArgumentException("Excess release atoms");
                    }
                    reserved = Math.subtractExact(reserved, quantityAtoms);
                }
                case FULFILL_RESERVED -> {
                    if (quantityAtoms > reserved) {
                        throw new IllegalArgumentException("Excess fulfillment atoms");
                    }
                    onHand = Math.subtractExact(onHand, quantityAtoms);
                    reserved = Math.subtractExact(reserved, quantityAtoms);
                }
            }
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException("Candidate stock arithmetic overflow", overflow);
        }
        return new State(scope, onHand, reserved);
    }
}
