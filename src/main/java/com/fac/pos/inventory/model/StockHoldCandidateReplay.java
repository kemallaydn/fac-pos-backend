package com.fac.pos.inventory.model;

import com.fac.pos.inventory.model.StockMovementArithmetic.Kind;
import com.fac.pos.inventory.model.StockMovementArithmetic.Scope;
import com.fac.pos.inventory.model.StockMovementArithmetic.State;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * SOURCE-ONLY candidate reservation lifecycle with explicit hold identities.
 *
 * This is an isolated, in-memory mathematical model, NOT authoritative stock,
 * a Spring bean, a durable journal, an idempotent API or checkout admission.
 * Approval, scope permission, opening stock and persisted concurrency must
 * be established independently before any real reservation is allowed.
 */
public final class StockHoldCandidateReplay {
    public static final int MAX_EVENTS = 1_000;

    private StockHoldCandidateReplay() {}

    public enum Action { PLACE, RELEASE, FULFILL }

    /**
     * Expected version is the version BEFORE the event. Request IDs identify
     * individual candidate actions; hold IDs identify the entire reservation.
     */
    public record Event(UUID requestId, UUID holdId, Scope scope,
            long expectedVersion, Action action, long quantityAtoms) {
        public Event {
            Objects.requireNonNull(requestId, "Candidate request ID required");
            Objects.requireNonNull(holdId, "Candidate hold ID required");
            Objects.requireNonNull(scope, "Candidate stock scope required");
            Objects.requireNonNull(action, "Candidate hold action required");
            if (expectedVersion < 0 || expectedVersion == Long.MAX_VALUE
                    || quantityAtoms <= 0
                    || quantityAtoms > StockMovementArithmetic.MAX_ATOMS) {
                throw new IllegalArgumentException("Invalid candidate hold event");
            }
        }
    }

    /** Closed holds remain as immutable tombstones to reject ID reuse. */
    public record Hold(long originalAtoms, long remainingAtoms,
            long releasedAtoms, long fulfilledAtoms) {
        public Hold {
            if (originalAtoms <= 0 || originalAtoms > StockMovementArithmetic.MAX_ATOMS
                    || remainingAtoms < 0 || releasedAtoms < 0 || fulfilledAtoms < 0
                    || Math.addExact(Math.addExact(remainingAtoms, releasedAtoms),
                        fulfilledAtoms) != originalAtoms) {
                throw new IllegalArgumentException("Invalid candidate hold balance");
            }
        }

        public boolean closed() {
            return remainingAtoms == 0;
        }
    }

    /** Defensive, read-only result. No persisted reservation/receipt exists. */
    public record Result(State state, long version, Map<UUID, Hold> holds, int appliedCount) {
        public Result {
            Objects.requireNonNull(state, "Candidate stock state required");
            holds = Map.copyOf(holds);
            if (version < 0 || appliedCount < 0 || appliedCount > MAX_EVENTS) {
                throw new IllegalArgumentException("Invalid candidate replay result");
            }
        }
    }

    /**
     * Simulates only new holds and their subsequent releases/fulfillments.
     * Requires zero opening reservations: pre-existing holds may not be
     * reconstructed from an untrusted aggregate reserved quantity.
     *
     * A duplicate request UUID (including an identical retry), stale/gapped
     * version, wrong scope, foreign hold, double release or double fulfill
     * rejects the WHOLE event stream without returning a partial result.
     */
    public static Result evaluate(State initial, long initialVersion, List<Event> events) {
        Objects.requireNonNull(initial, "Opening candidate state required");
        Objects.requireNonNull(events, "Candidate hold events required");
        if (initialVersion < 0 || initialVersion == Long.MAX_VALUE
                || events.size() > MAX_EVENTS || initial.reservedAtoms() != 0) {
            throw new IllegalArgumentException("Invalid candidate hold replay baseline");
        }
        var ordered = List.copyOf(events);
        State state = initial;
        long version = initialVersion;
        Map<UUID, Hold> holds = new HashMap<>();
        Set<UUID> requestIds = new HashSet<>();

        for (var event : ordered) {
            if (!event.scope().equals(initial.scope())
                    || event.expectedVersion() != version
                    || !requestIds.add(event.requestId())
                    || version == Long.MAX_VALUE - 1) {
                throw new IllegalArgumentException("Invalid candidate hold event stream");
            }

            if (event.action() == Action.PLACE) {
                // Tombstones block re-opening a closed or already active hold ID.
                if (holds.containsKey(event.holdId())) {
                    throw new IllegalArgumentException("Repeated candidate hold ID");
                }
                state = StockMovementArithmetic.simulate(
                    state, event.scope(), Kind.RESERVE, event.quantityAtoms());
                holds.put(event.holdId(), new Hold(event.quantityAtoms(),
                    event.quantityAtoms(), 0, 0));
            } else {
                Hold before = holds.get(event.holdId());
                if (before == null || event.quantityAtoms() > before.remainingAtoms()) {
                    throw new IllegalArgumentException("Unknown or over-consumed candidate hold");
                }
                Kind movement = event.action() == Action.RELEASE
                    ? Kind.RELEASE : Kind.FULFILL_RESERVED;
                state = StockMovementArithmetic.simulate(
                    state, event.scope(), movement, event.quantityAtoms());
                holds.put(event.holdId(), new Hold(before.originalAtoms(),
                    Math.subtractExact(before.remainingAtoms(), event.quantityAtoms()),
                    event.action() == Action.RELEASE
                        ? Math.addExact(before.releasedAtoms(), event.quantityAtoms())
                        : before.releasedAtoms(),
                    event.action() == Action.FULFILL
                        ? Math.addExact(before.fulfilledAtoms(), event.quantityAtoms())
                        : before.fulfilledAtoms()));
            }
            version = Math.addExact(version, 1);
        }

        long accountedReserved = 0;
        for (Hold hold : holds.values()) {
            accountedReserved = Math.addExact(accountedReserved, hold.remainingAtoms());
        }
        if (accountedReserved != state.reservedAtoms()) {
            throw new IllegalArgumentException("Candidate hold accounting mismatch");
        }
        return new Result(state, version, holds, ordered.size());
    }
}
