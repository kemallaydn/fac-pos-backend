package com.fac.pos.catalog.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalCatalogBarcode;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.repository.InternalCatalogBarcodeRepository;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.SliceImpl;
import org.springframework.security.access.AccessDeniedException;

/** B1.3 identity-only admin listing: no provider, price, stock or payment. */
class InternalCatalogMasterListTest {
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final InternalCatalogProductRepository products =
        mock(InternalCatalogProductRepository.class);
    private final InternalCatalogBarcodeRepository barcodes =
        mock(InternalCatalogBarcodeRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final InternalCatalogMasterService service =
        new InternalCatalogMasterService(authorization, products, barcodes, audit);

    private final UUID merchantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @Test
    void invalidPagingIsRejectedBeforeAnyAuthenticationOrRepositoryLookup() {
        for (int[] pair : new int[][] {{-1, 20}, {1001, 20}, {0, 0}, {0, 51}}) {
            assertThrows(IllegalArgumentException.class,
                () -> service.listProducts("owner", merchantId, storeId, pair[0], pair[1]));
        }
        assertThrows(IllegalArgumentException.class,
            () -> service.listProducts("owner", null, storeId, 0, 20));
        verifyNoInteractions(authorization, products, barcodes, audit);
    }

    @Test
    void deniedManagerAuthorizationCannotProbeCatalogRepositories() {
        when(authorization.requireStorePermission("cashier", merchantId, storeId,
            PosPermission.MANAGE_CATALOG)).thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class,
            () -> service.listProducts("cashier", merchantId, storeId, 0, 20));
        verifyNoInteractions(products, barcodes, audit);
    }

    @Test
    void boundedPageContainsAllSortedExactBarcodesAndNeverAuditsRead() {
        var productId = UUID.randomUUID();
        var timestamp = Instant.parse("2026-12-01T10:00:00Z");
        var product = new InternalCatalogProduct(productId, merchantId,
            "SKU-1", "Elma", timestamp);
        when(products.findByMerchantIdAndActiveTrue(eq(merchantId), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(
                List.of(product), PageRequest.of(0, 20), false));
        when(barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(
                eq(merchantId), anyCollection(), eq(PageRequest.of(0, 201)))).thenReturn(List.of(
            new InternalCatalogBarcode(UUID.randomUUID(), merchantId,
                productId, "000000123", timestamp),
            new InternalCatalogBarcode(UUID.randomUUID(), merchantId,
                productId, "000123", timestamp)));
        var result = service.listProducts("manager", merchantId, storeId, 0, 20);
        assertEquals(merchantId, result.merchantId());
        assertEquals(storeId, result.storeId());
        assertEquals(0, result.page());
        assertEquals(20, result.limit());
        assertFalse(result.hasNext());
        assertEquals(1, result.products().size());
        assertEquals(productId, result.products().get(0).id());
        assertEquals("SKU-1", result.products().get(0).sku());
        assertEquals(List.of("000000123", "000123"), result.products().get(0).barcodes());
        verify(authorization).requireStorePermission("manager", merchantId, storeId,
            PosPermission.MANAGE_CATALOG);
        verifyNoInteractions(audit);
    }


    @Test
    void searchRejectsMalformedTermsBeforeAnyDatabaseAccess() {
        for (String query : new String[]{" leading", "trailing ", "line\nfeed",
                "x".repeat(65), "El\ud800ma", "El\udc00ma", "\udc00\ud800", "El\u0080ma"}) {
            assertThrows(IllegalArgumentException.class,
                () -> service.listProducts("owner", merchantId, storeId, 0, 20, query));
        }
        for (String query : new String[]{"El\ud800ma", "El\udc00ma", "\udc00\ud800", "El\u0080ma"}) {
            assertThrows(IllegalArgumentException.class,
                () -> service.searchForAttestedTerminal("reader", merchantId, storeId,
                    UUID.randomUUID(), query, 0, 20));
        }
        verifyNoInteractions(authorization, products, barcodes, audit);
    }

    @Test
    void deniedSearchNeverQueriesProductOrBarcodeTables() {
        when(authorization.requireStorePermission("cashier", merchantId, storeId,
            PosPermission.MANAGE_CATALOG)).thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class,
            () -> service.listProducts("cashier", merchantId, storeId, 0, 20, "0000123"));
        verifyNoInteractions(products, barcodes, audit);
    }

    @Test
    void searchUsesBoundedMerchantScopeWithoutPriceOrStockFields() {
        UUID id = UUID.randomUUID();
        var stamp = Instant.parse("2026-12-01T10:00:00Z");
        var product = new InternalCatalogProduct(id, merchantId, "SKU-APPLE", "Red apple", stamp);
        when(products.searchActiveMerchantIdentity(eq(merchantId), eq("00000123"),
                any(Pageable.class))).thenReturn(
            new SliceImpl<>(List.of(product), PageRequest.of(0, 20), false));
        when(barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(
                eq(merchantId), anyCollection(), eq(PageRequest.of(0, 201)))).thenReturn(List.of(
            new InternalCatalogBarcode(UUID.randomUUID(), merchantId,
                id, "00000123", stamp)));
        var result = service.listProducts("manager", merchantId, storeId, 0, 20,
            "00000123");
        assertEquals(1, result.products().size());
        assertEquals(List.of("00000123"), result.products().get(0).barcodes());
        verify(authorization).requireStorePermission("manager", merchantId, storeId,
            PosPermission.MANAGE_CATALOG);
        verify(products).searchActiveMerchantIdentity(eq(merchantId), eq("00000123"),
            any(Pageable.class));
        verifyNoInteractions(audit);
    }

    @Test
    void emptyAndIncompleteCatalogDoNotFabricateBarcodes() {
        when(products.findByMerchantIdAndActiveTrue(eq(merchantId), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(List.of(), PageRequest.of(0, 20), false));
        assertTrue(service.listProducts("owner", merchantId, storeId, 0, 20)
            .products().isEmpty());
        verifyNoInteractions(barcodes);

        var productId = UUID.randomUUID();
        var product = new InternalCatalogProduct(productId, merchantId,
            "BROKEN", "No barcode", Instant.now());
        when(products.findByMerchantIdAndActiveTrue(eq(merchantId), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(List.of(product), PageRequest.of(0, 20), false));
        when(barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(
            eq(merchantId), anyCollection(), eq(PageRequest.of(0, 201)))).thenReturn(List.of());
        assertThrows(IllegalStateException.class,
            () -> service.listProducts("owner", merchantId, storeId, 0, 20));
        verifyNoInteractions(audit);
    }

    @Test
    void aliasBoundUsesActualProductCountAndRejectsPerProductOverflowBelowPageCap() {
        UUID first = UUID.fromString("f0000000-0000-0000-0000-000000000001"),
            second = UUID.fromString("70000000-0000-0000-0000-000000000001");
        var stamp = Instant.parse("2026-12-01T10:00:00Z");
        var rows = List.of(
            new InternalCatalogProduct(first, merchantId, "SKU-A", "Elma", stamp),
            new InternalCatalogProduct(second, merchantId, "SKU-B", "Armut", stamp));
        when(products.findByMerchantIdAndActiveTrue(eq(merchantId), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(rows, PageRequest.of(0, 50), false));
        var firstCodes = java.util.stream.IntStream.range(0, 201)
            .mapToObj(i -> new InternalCatalogBarcode(UUID.randomUUID(), merchantId,
                first, "A-" + i, stamp)).toList();
        var secondCodes = java.util.stream.IntStream.range(0, 200)
            .mapToObj(i -> new InternalCatalogBarcode(UUID.randomUUID(), merchantId,
                second, "B-" + i, stamp)).toList();
        var valid = java.util.stream.Stream.concat(firstCodes.subList(0, 200).stream(),
            secondCodes.stream()).toList();
        var uneven = java.util.stream.Stream.concat(firstCodes.stream(),
            secondCodes.subList(0, 1).stream()).toList();
        when(barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(
                eq(merchantId), eq(List.of(first, second)), eq(PageRequest.of(0, 401))))
            .thenReturn(valid, uneven);

        var result = service.listProducts("owner", merchantId, storeId, 0, 50);
        assertEquals(List.of(200, 200), result.products().stream()
            .map(item -> item.barcodes().size()).toList());
        assertThrows(IllegalStateException.class,
            () -> service.listProducts("owner", merchantId, storeId, 0, 50));
        verify(barcodes, times(2)).findByMerchantIdAndProductIdInOrderByBarcodeAsc(
            merchantId, List.of(first, second), PageRequest.of(0, 401));
        verifyNoInteractions(audit);
    }

    @Test
    void malformedProductSlicesFailClosedBeforeAliasReadOnBothRoutes() {
        var stamp = Instant.parse("2026-12-01T10:00:00Z");
        var one = new InternalCatalogProduct(UUID.randomUUID(), merchantId, "SKU-A", "Elma", stamp);
        var two = new InternalCatalogProduct(UUID.randomUUID(), merchantId, "SKU-B", "Elma", stamp);
        var three = new InternalCatalogProduct(UUID.randomUUID(), merchantId, "SKU-C", "Elma", stamp);
        var foreign = new InternalCatalogProduct(UUID.randomUUID(), UUID.randomUUID(), "FOREIGN", "Elma", stamp);
        var disabled = new InternalCatalogProduct(UUID.randomUUID(), merchantId, "OLD", "Elma", stamp);
        disabled.disable(stamp.plusSeconds(1));
        var terminalId = UUID.randomUUID();
        for (var malformed : List.of(
            new SliceImpl<InternalCatalogProduct>(List.of(), PageRequest.of(0, 2), true),
            new SliceImpl<>(List.of(one), PageRequest.of(0, 2), true),
            new SliceImpl<>(List.of(one, two, three), PageRequest.of(0, 2), false),
            new SliceImpl<>(List.of(one, one), PageRequest.of(0, 2), false),
            new SliceImpl<>(List.of(foreign), PageRequest.of(0, 2), false),
            new SliceImpl<>(List.of(disabled), PageRequest.of(0, 2), false))) {
            when(products.searchActiveMerchantIdentity(eq(merchantId), eq("Elma"), any(Pageable.class)))
                .thenReturn(malformed);
            assertThrows(IllegalStateException.class,
                () -> service.listProducts("owner", merchantId, storeId, 0, 2, "Elma"));
            assertThrows(IllegalStateException.class,
                () -> service.searchForAttestedTerminal("reader", merchantId, storeId, terminalId,
                    "Elma", 0, 2));
        }
        verifyNoInteractions(barcodes, audit);
    }

    @Test
    void exactDuplicateSkuCannotReachAliasesOnEitherListRoute() {
        var stamp = Instant.parse("2026-12-01T10:00:00Z");
        var first = new InternalCatalogProduct(UUID.randomUUID(), merchantId, "SKU-01", "Elma", stamp);
        var second = new InternalCatalogProduct(UUID.randomUUID(), merchantId, "SKU-01", "Elma", stamp);
        var malformed = new SliceImpl<>(List.of(first, second), PageRequest.of(0, 20), false);
        when(products.findByMerchantIdAndActiveTrue(eq(merchantId), any(Pageable.class))).thenReturn(malformed);
        when(products.searchActiveMerchantIdentity(eq(merchantId), eq("Elma"), any(Pageable.class))).thenReturn(malformed);
        assertThrows(IllegalStateException.class,
            () -> service.listProducts("owner", merchantId, storeId, 0, 20));
        assertThrows(IllegalStateException.class,
            () -> service.listProducts("owner", merchantId, storeId, 0, 20, "Elma"));
        assertThrows(IllegalStateException.class,
            () -> service.searchForAttestedTerminal("reader", merchantId, storeId, UUID.randomUUID(), "Elma", 0, 20));
        verifyNoInteractions(barcodes, audit);
    }

    @Test
    void caseAndLeadingZeroSkuVariantsRemainDistinctExactIdentities() {
        var stamp = Instant.parse("2026-12-01T10:00:00Z");
        var rows = List.of(
            new InternalCatalogProduct(UUID.fromString("f0000000-0000-0000-0000-000000000001"), merchantId, "SKU-01", "Elma", stamp),
            new InternalCatalogProduct(UUID.fromString("80000000-0000-0000-0000-000000000001"), merchantId, "sku-01", "Elma", stamp),
            new InternalCatalogProduct(UUID.fromString("70000000-0000-0000-0000-000000000001"), merchantId, "SKU-1", "Elma", stamp));
        var slice = new SliceImpl<>(rows, PageRequest.of(0, 20), false);
        when(products.findByMerchantIdAndActiveTrue(eq(merchantId), any(Pageable.class))).thenReturn(slice);
        when(products.searchActiveMerchantIdentity(eq(merchantId), eq("Elma"), any(Pageable.class))).thenReturn(slice);
        when(barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(eq(merchantId),
            eq(rows.stream().map(InternalCatalogProduct::getId).toList()), eq(PageRequest.of(0, 601))))
            .thenReturn(java.util.stream.IntStream.range(0, rows.size()).mapToObj(i ->
                new InternalCatalogBarcode(UUID.randomUUID(), merchantId, rows.get(i).getId(), "B"+i, stamp)).toList());
        var expected = List.of("SKU-01","sku-01","SKU-1");
        assertEquals(expected, service.listProducts("owner", merchantId, storeId, 0, 20)
            .products().stream().map(InternalCatalogMasterService.ListedProduct::sku).toList());
        assertEquals(expected, service.searchForAttestedTerminal("reader", merchantId, storeId, UUID.randomUUID(),
            "Elma", 0, 20).products().stream().map(InternalCatalogMasterService.ListedProduct::sku).toList());
        verifyNoInteractions(audit);
    }

    @Test
    void duplicateExactAliasesWithinOrAcrossProductsNeverPublishList() {
        var stamp = Instant.parse("2026-12-01T10:00:00Z");
        var first = new InternalCatalogProduct(UUID.fromString("f0000000-0000-0000-0000-000000000001"), merchantId, "SKU-A", "Elma", stamp);
        var second = new InternalCatalogProduct(UUID.fromString("70000000-0000-0000-0000-000000000001"), merchantId, "SKU-B", "Elma", stamp);
        when(products.findByMerchantIdAndActiveTrue(eq(merchantId), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(List.of(first, second), PageRequest.of(0, 20), false));
        var exact = new InternalCatalogBarcode(UUID.randomUUID(), merchantId, first.getId(), "000123", stamp);
        var distinct = new InternalCatalogBarcode(UUID.randomUUID(), merchantId, second.getId(), "0000123", stamp);
        var sameProductDuplicate = new InternalCatalogBarcode(UUID.randomUUID(), merchantId, first.getId(), "000123", stamp);
        var otherProductDuplicate = new InternalCatalogBarcode(UUID.randomUUID(), merchantId, second.getId(), "000123", stamp);
        when(barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(eq(merchantId),
                eq(List.of(first.getId(), second.getId())), eq(PageRequest.of(0, 401))))
            .thenReturn(List.of(distinct, exact), List.of(distinct, exact, sameProductDuplicate),
                List.of(exact, otherProductDuplicate));
        var result = service.listProducts("owner", merchantId, storeId, 0, 20);
        assertEquals(List.of("000123"), result.products().getFirst().barcodes());
        assertEquals(List.of("0000123"), result.products().getLast().barcodes());
        assertThrows(IllegalStateException.class,
            () -> service.listProducts("owner", merchantId, storeId, 0, 20));
        assertThrows(IllegalStateException.class,
            () -> service.listProducts("owner", merchantId, storeId, 0, 20));
        verifyNoInteractions(audit);
    }


    @Test
    void reversedTimestampOrUnsignedUuidOrderFailsBeforeAliasLookup() {
        var stamp = Instant.parse("2026-12-01T10:00:00Z");
        var high = new InternalCatalogProduct(UUID.fromString("f0000000-0000-0000-0000-000000000001"), merchantId, "SKU-H", "Elma", stamp);
        var low = new InternalCatalogProduct(UUID.fromString("70000000-0000-0000-0000-000000000001"), merchantId, "SKU-L", "Elma", stamp);
        var newer = new InternalCatalogProduct(UUID.randomUUID(), merchantId, "SKU-N", "Elma", stamp.plusSeconds(1));
        for (var invalid : List.of(List.of(low, high), List.of(high, newer))) {
            var slice = new SliceImpl<>(invalid, PageRequest.of(0, 20), false);
            when(products.findByMerchantIdAndActiveTrue(eq(merchantId), any(Pageable.class))).thenReturn(slice);
            when(products.searchActiveMerchantIdentity(eq(merchantId), eq("Elma"), any(Pageable.class))).thenReturn(slice);
            assertThrows(IllegalStateException.class, () -> service.listProducts("owner", merchantId, storeId, 0, 20));
            assertThrows(IllegalStateException.class, () -> service.searchForAttestedTerminal("reader", merchantId, storeId,
                UUID.randomUUID(), "Elma", 0, 20));
        }
        verifyNoInteractions(barcodes, audit);
    }
}
