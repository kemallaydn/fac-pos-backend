package com.fac.pos.catalog.service;

import com.fac.pos.catalog.entity.InternalUnitConversionCandidate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A strict source-only forest rule, NOT a metrological approval.
 *
 * Reject an unsafe existing snapshot as well as any new edge closing a path.
 * A disconnected corrupted component must not be silently accepted while
 * adding another candidate. The merchant-wide snapshot is read under a
 * transaction-held lock by the caller.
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
        // Disjoint-set validation checks the ENTIRE persisted snapshot, not
        // just paths reachable from the two proposed endpoints. Duplicate
        // edges, self loops and pre-existing cycles all fail closed.
        Map<UUID, UUID> parent = new HashMap<>();
        for (var edge : existing) {
            if (edge == null || edge.getStatus()
                    != InternalUnitConversionCandidate.Status.PROPOSED_UNVERIFIED) {
                throw new IllegalArgumentException("Invalid conversion graph entry");
            }
            UUID lower = edge.getLowerUnitId();
            UUID upper = edge.getUpperUnitId();
            if (lower == null || upper == null || lower.equals(upper)) {
                throw new IllegalArgumentException("Invalid conversion graph endpoints");
            }
            if (!union(parent, lower, upper)) {
                throw new IllegalArgumentException("Existing conversion graph is not a forest");
            }
        }
        if (!union(parent, from, to)) {
            throw new IllegalArgumentException("Conversion would close an existing path");
        }
    }

    private static UUID root(Map<UUID, UUID> parent, UUID node) {
        parent.putIfAbsent(node, node);
        UUID value = node;
        while (!parent.get(value).equals(value)) {
            value = parent.get(value);
        }
        UUID root = value;
        value = node;
        while (!parent.get(value).equals(value)) {
            UUID next = parent.get(value);
            parent.put(value, root);
            value = next;
        }
        return root;
    }

    private static boolean union(Map<UUID, UUID> parent, UUID left, UUID right) {
        UUID a = root(parent, left);
        UUID b = root(parent, right);
        if (a.equals(b)) return false;
        parent.put(a, b);
        return true;
    }
}
