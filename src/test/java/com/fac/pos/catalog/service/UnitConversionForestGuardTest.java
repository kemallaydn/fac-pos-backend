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
