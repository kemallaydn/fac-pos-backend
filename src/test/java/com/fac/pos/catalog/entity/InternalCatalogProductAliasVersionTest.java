package com.fac.pos.catalog.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The JPA @Version is only incremented if the alias write dirties a column.
 * A same-tick clock return must not silently permit a second stale writer.
 */
class InternalCatalogProductAliasVersionTest {
    private static Instant timestamp(InternalCatalogProduct product) throws Exception {
        Field field = InternalCatalogProduct.class.getDeclaredField("updatedAt");
        field.setAccessible(true);
        return (Instant) field.get(product);
    }

    @Test
    void aliasWriteAlwaysAdvancesTimestampForSameTickOrClockRewind() throws Exception {
        Instant first = Instant.parse("2026-12-09T14:00:00.000000Z");
        var product = new InternalCatalogProduct(
            UUID.randomUUID(), UUID.randomUUID(), "SKU-EXACT", "Elma", first);

        product.markBarcodeAliasAdded(first);
        assertEquals(first.plusNanos(1_000), timestamp(product));

        product.markBarcodeAliasAdded(first);
        assertEquals(first.plusNanos(2_000), timestamp(product));

        product.markBarcodeAliasAdded(first.minusSeconds(1));
        assertEquals(first.plusNanos(3_000), timestamp(product));

        product.markBarcodeAliasAdded(first.plusSeconds(3));
        assertEquals(first.plusSeconds(3), timestamp(product));
        assertEquals("SKU-EXACT", product.getSku());
        assertEquals("Elma", product.getDescription());
        assertTrue(product.isActive());
    }

    @Test
    void nullClockInstantCannotMarkAlias() {
        var product = new InternalCatalogProduct(
            UUID.randomUUID(), UUID.randomUUID(), "SKU-EXACT", "Elma",
            Instant.parse("2026-12-09T14:00:00Z"));
        assertThrows(NullPointerException.class,
            () -> product.markBarcodeAliasAdded(null));
    }
}
