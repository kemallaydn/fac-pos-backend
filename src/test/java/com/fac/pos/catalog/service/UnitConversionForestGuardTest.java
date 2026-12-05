package com.fac.pos.catalog.service;

import static org.junit.jupiter.api.Assertions.*;
import com.fac.pos.catalog.entity.InternalUnitConversionCandidate;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UnitConversionForestGuardTest {
    private static InternalUnitConversionCandidate edge(UUID a, UUID b) {
        UUID low = InternalUnitConversionCandidateService.comparePostgresUuid(a, b) < 0 ? a : b;
        UUID high = low.equals(a) ? b : a;
        return new InternalUnitConversionCandidate(UUID.randomUUID(),
            UUID.randomUUID(), UUID.randomUUID(), low, high,
            new UnverifiedUnitRatio(2, 1), UUID.randomUUID(), Instant.now());
    }

    @Test void acceptsIndependentEdgeAndRejectsEveryClosedPath() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        var edges = List.of(edge(a,b), edge(b,c));
        assertThrows(IllegalArgumentException.class,
            () -> UnitConversionForestGuard.requireNoCycle(a,c,edges));
        assertThrows(IllegalArgumentException.class,
            () -> UnitConversionForestGuard.requireNoCycle(c,a,edges));
        assertDoesNotThrow(() ->
            UnitConversionForestGuard.requireNoCycle(a,UUID.randomUUID(),edges));
    }


    @Test void refusesDisconnectedPreExistingCycleAndDuplicatePair() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        UUID unrelatedFrom = UUID.randomUUID(), unrelatedTo = UUID.randomUUID();
        // A pre-existing three-edge cycle must be rejected even when the new
        // proposal is in an unrelated component of the merchant snapshot.
        assertThrows(IllegalArgumentException.class, () ->
            UnitConversionForestGuard.requireNoCycle(unrelatedFrom, unrelatedTo,
                List.of(edge(a, b), edge(b, c), edge(c, a))));

        // Duplicate edges are also a two-edge cycle in an undirected forest.
        assertThrows(IllegalArgumentException.class, () ->
            UnitConversionForestGuard.requireNoCycle(unrelatedFrom, unrelatedTo,
                List.of(edge(a, b), edge(a, b))));
    }

    @Test void acceptsIndependentComponentsAndRejectsPathClosure() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        UUID c = UUID.randomUUID(), d = UUID.randomUUID();
        var edges = List.of(edge(a, b), edge(c, d));
        assertDoesNotThrow(() ->
            UnitConversionForestGuard.requireNoCycle(b, c, edges));
        assertThrows(IllegalArgumentException.class, () ->
            UnitConversionForestGuard.requireNoCycle(a, b, edges));
    }

    @Test void rejectsIncompleteOrOversizedGraphSnapshot() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class,
            () -> UnitConversionForestGuard.requireNoCycle(a,b,null));
        assertThrows(IllegalArgumentException.class,
            () -> UnitConversionForestGuard.requireNoCycle(a,a,List.of()));
        var repeated = java.util.Collections.nCopies(2001, edge(a,b));
        assertThrows(IllegalArgumentException.class,
            () -> UnitConversionForestGuard.requireNoCycle(a,UUID.randomUUID(),repeated));
    }
}
