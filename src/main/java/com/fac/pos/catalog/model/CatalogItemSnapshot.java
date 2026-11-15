package com.fac.pos.catalog.model;

/**
 * Only fields actually observed in the legacy PMS item response.
 * Deliberately excludes price, tax, inventory quantity and monetary units.
 */
public record CatalogItemSnapshot(String barcode, String stockCode, String description) {
}
