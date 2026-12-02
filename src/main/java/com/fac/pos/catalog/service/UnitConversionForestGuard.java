package com.fac.pos.catalog.service;

import com.fac.pos.catalog.entity.InternalUnitConversionCandidate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A strict source-only forest rule, NOT a metrological approval.
 *
 * Reject all edges that close an existing path (even when ratios agree).
 * This means inconsistent cycles cannot enter through the authorized service.
 * The complete merchant edge snapshot is read under a transaction-held lock.
 */
public final class UnitConversionForestGuard {
    private static final int MAX_EDGES = 2000;

    private UnitConversionForestGuard() {}

    public static void requireNoCycle(UUID from, UUID to,
            List<InternalUnitConversionCandidate> existing) {
        if (from == null || to == null || from.equals(to) || existing == null
                || existing.size() > MAX_EDGES) {
            throw new IllegalArgumentException("Unsafe candidate conversion graph");
        }
        Map<UUID, List<UUID>> adjacent = new HashMap<>();
        for (var edge : existing) {
            if (edge == null || edge.getStatus()
                    != InternalUnitConversionCandidate.Status.PROPOSED_UNVERIFIED) {
                throw new IllegalArgumentException("Invalid conversion graph entry");
            }
            adjacent.computeIfAbsent(edge.getLowerUnitId(), ignored -> new ArrayList<>())
                .add(edge.getUpperUnitId());
            adjacent.computeIfAbsent(edge.getUpperUnitId(), ignored -> new ArrayList<>())
                .add(edge.getLowerUnitId());
        }
        Set<UUID> visited = new HashSet<>();
        ArrayDeque<UUID> queue = new ArrayDeque<>();
        queue.add(from);
        visited.add(from);
        while (!queue.isEmpty()) {
            UUID current = queue.remove();
            if (current.equals(to)) {
                throw new IllegalArgumentException("Conversion would close an existing path");
            }
            for (UUID neighbor : adjacent.getOrDefault(current, List.of())) {
                if (visited.add(neighbor)) queue.add(neighbor);
            }
        }
    }
}
