package com.fac.pos.catalog.model;

import java.util.Objects;

/** An UNKNOWN result must not be interpreted as product absence or price zero. */
public record CatalogLookupResult(CatalogLookupStatus status, CatalogItemSnapshot item) {
    public CatalogLookupResult {
        Objects.requireNonNull(status, "status");
        if ((status == CatalogLookupStatus.FOUND) != (item != null)) {
            throw new IllegalArgumentException("Only FOUND results can contain a product");
        }
    }

    public static CatalogLookupResult found(CatalogItemSnapshot item) {
        return new CatalogLookupResult(CatalogLookupStatus.FOUND, Objects.requireNonNull(item));
    }

    public static CatalogLookupResult notFound() {
        return new CatalogLookupResult(CatalogLookupStatus.NOT_FOUND, null);
    }

    public static CatalogLookupResult unknown() {
        return new CatalogLookupResult(CatalogLookupStatus.UNKNOWN, null);
    }
}
