package com.fac.pos.inventory.model;

import com.fac.pos.inventory.model.StockMovementArithmetic.Kind;
import com.fac.pos.inventory.model.StockMovementArithmetic.Scope;
import com.fac.pos.inventory.model.StockMovementArithmetic.State;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Pure, in-memory candidate event replay. NOT a durable inventory journal.
 * Does not provide atomic database writes, ownership or payment authority.
 */
public final class StockMovementReplay {
    public static final int MAX_EVENTS = 1_000;

    private StockMovementReplay() {}

    /** Expected version is the state version BEFORE this hypothetical event. */
    public record Event(UUID requestId, Scope scope, long expectedVersion,
            Kind kind, long quantityAtoms) {
        public Event {
            Objects.requireNonNull(requestId);
            Objects.requireNonNull(scope);
            Objects.requireNonNull(kind);
            if (expectedVersion < 0 || expectedVersion == Long.MAX_VALUE) {
                throw new IllegalArgumentException("Invalid candidate event version");
            }
        }
    }

    public record Result(State state, long version, int appliedCount) {
        public Result {
            Objects.requireNonNull(state);
            if (version < 0 || appliedCount < 0) {
                throw new IllegalArgumentException("Invalid replay result");
            }
        }
    }

    /**
     * Validate the entire ordered candidate stream before publishing a Result.
     * A duplicate request UUID is rejected even for an identical payload.
     * Real durable idempotent replay must be implemented in a transaction.
     */
    public static Result evaluate(State initial, long initialVersion, List<Event> events) {
        Objects.requireNonNull(initial);
        Objects.requireNonNull(events);
        if (events.size() > MAX_EVENTS) {
            throw new IllegalArgumentException("Too many candidate stock events");
        }
        if (initialVersion < 0 || initialVersion == Long.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid initial candidate version");
        }
        State current = initial;
        long version = initialVersion;
        Set<UUID> requestIds = new HashSet<>();
        for (Event event : events) {
            Objects.requireNonNull(event);
            if (!event.scope().equals(initial.scope()) ||
                    event.expectedVersion() != version ||
                    !requestIds.add(event.requestId())) {
                throw new IllegalArgumentException("Invalid candidate stock event stream");
            }
            if (version == Long.MAX_VALUE - 1) {
                throw new IllegalArgumentException("Candidate event version exhausted");
            }
            current = StockMovementArithmetic.simulate(
                current, event.scope(), event.kind(), event.quantityAtoms());
            version = Math.addExact(version, 1);
        }
        return new Result(current, version, events.size());
    }
}
