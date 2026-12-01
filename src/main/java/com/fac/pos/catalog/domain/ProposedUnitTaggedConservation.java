package com.fac.pos.catalog.domain;

import com.fac.pos.catalog.domain.ProposedUnitRatio.ExactQuantity;
import java.util.List;
import java.util.Objects;

/**
 * PROPOSED, pure unit-aware mathematical quantity conservation.
 *
 * A provider unit code is NOT a verified UnitTag. Callers must supply an
 * explicitly validated canonical tag from an independently approved contract.
 * No unit conversion, weight/barcode decoding, VAT, price or sale authority.
 */
public final class ProposedUnitTaggedConservation {
    private ProposedUnitTaggedConservation() {}

    /**
     * Opaque, exact unit identity supplied by the caller. Strict canonical
     * ASCII prevents accidental case folding, whitespace or empty identity.
     * These code limits are engineering bounds, NOT PMS unit definitions.
     */
    public record UnitTag(String value) {
        public UnitTag {
            Objects.requireNonNull(value, "Explicit unit tag required");
            if (!value.matches("[A-Z][A-Z0-9_-]{0,15}")) {
                throw new IllegalArgumentException("Unit tag must be canonical");
            }
        }
    }

    /** Exact rational value tagged with a non-inferred unit identity. */
    public record TaggedQuantity(UnitTag unit, ExactQuantity quantity) {
        public TaggedQuantity {
            Objects.requireNonNull(unit, "Unit tag required");
            Objects.requireNonNull(quantity, "Quantity required");
        }
    }

    /**
     * First reject mixed units; then require exact fraction conservation using
     * the existing proposed rational model (including its 500-part bound).
     * No implicit KG-to-G, pieces-to-mass, normalization or rounding.
     */
    public static void requireConserved(
            TaggedQuantity original, List<TaggedQuantity> allocations) {
        Objects.requireNonNull(original, "Source quantity required");
        Objects.requireNonNull(allocations, "Allocations required");
        var snapshot = List.copyOf(allocations);
        for (var allocation : snapshot) {
            if (!original.unit().equals(allocation.unit())) {
                throw new IllegalArgumentException("Cannot conserve across different units");
            }
        }
        ProposedRationalQuantityConservation.requireConserved(
                original.quantity(), snapshot.stream().map(TaggedQuantity::quantity).toList());
    }
}
