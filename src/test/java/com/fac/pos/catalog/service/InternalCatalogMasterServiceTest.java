package com.fac.pos.catalog.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalCatalogBarcode;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.repository.InternalCatalogBarcodeRepository;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.SliceImpl;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;

class InternalCatalogMasterServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final InternalCatalogProductRepository products =
        mock(InternalCatalogProductRepository.class);
    private final InternalCatalogBarcodeRepository barcodes =
        mock(InternalCatalogBarcodeRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final InternalCatalogMasterService service =
        new InternalCatalogMasterService(auth, products, barcodes, audit);

    @BeforeEach
    void scopedAuth() {
        when(auth.requireStorePermission("owner", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                user, merchant, store, MerchantRole.OWNER));
        when(auth.requireStorePermission("reader", merchant, store, PosPermission.READ_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                user, merchant, store, MerchantRole.CASHIER));
    }

    @Test
    void registersExactBarcodeAndAuditsIdentityOnly() {
        var result = service.register("owner", merchant, store, "SKU-1", "Elma", "0001234567890");
        assertEquals("0001234567890", result.barcode());
        verify(products).saveAndFlush(any(InternalCatalogProduct.class));
        verify(barcodes).saveAndFlush(any(InternalCatalogBarcode.class));
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(user),
            eq("INTERNAL_CATALOG_PRODUCT_CREATED"), eq(result.id()), isNull());
    }

    @Test
    void deniesUnauthorizedWriterBeforeAccessOrAudit() {
        when(auth.requireStorePermission("cashier", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class, () ->
            service.register("cashier", merchant, store, "SKU", "Product", "000123"));
        verifyNoInteractions(products, barcodes, audit);
    }

    @Test
    void rejectsMalformedOrControlCharactersWithoutStorage() {
        assertThrows(IllegalArgumentException.class, () ->
            service.register("owner", merchant, store, " SKU", "Product", "000123"));
        assertThrows(IllegalArgumentException.class, () ->
            service.register("owner", merchant, store, "SKU", "Product", "000 123"));
        assertThrows(IllegalArgumentException.class, () ->
            service.register("owner", merchant, store, "SKU", " Bad", "000123"));
        assertThrows(IllegalArgumentException.class, () ->
            service.register("owner", merchant, store, "SKU", "Bad\nName", "000123"));
        for (String invalid : new String[]{"El\ud800ma", "El\udc00ma", "\udc00\ud800", "El\u0080ma"}) {
            assertThrows(IllegalArgumentException.class, () ->
                service.register("owner", merchant, store, "SKU", invalid, "000123"));
        }
        verifyNoInteractions(auth, products, barcodes, audit);
    }

    @Test
    void rejectedDuplicateDoesNotAttemptLaterWrites() {
        when(products.saveAndFlush(any())).thenThrow(
            new DataIntegrityViolationException("duplicate"));
        assertThrows(DataIntegrityViolationException.class, () ->
            service.register("owner", merchant, store, "SKU", "Product", "000123"));
        verifyNoInteractions(barcodes, audit);
    }

    @Test
    void lookupRetainsExactBarcodeAndMerchantBoundary() {
        UUID id = UUID.randomUUID();
        when(barcodes.findByMerchantIdAndBarcode(merchant, "000123"))
            .thenReturn(Optional.of(new InternalCatalogBarcode(
                UUID.randomUUID(), merchant, id, "000123", Instant.now())));
        when(products.findByIdAndMerchantIdAndActiveTrue(id, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(
                id, merchant, "SKU", "Product", Instant.now())));
        var found = service.findByBarcode("reader", merchant, store, "000123").orElseThrow();
        assertEquals("000123", found.barcode());
        assertEquals("SKU", found.stockCode());
        assertEquals("Product", found.description());
        assertEquals(Optional.empty(), service.findByBarcode("reader", merchant, store, "OTHER"));
        verify(products).findByIdAndMerchantIdAndActiveTrue(id, merchant);
        verifyNoInteractions(audit);
    }

    @Test
    void unauthorizedReaderNeverQueriesCatalog() {
        when(auth.requireStorePermission("bad", merchant, store, PosPermission.READ_CATALOG))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class, () ->
            service.findByBarcode("bad", merchant, store, "000123"));
        verifyNoInteractions(products, barcodes, audit);
    }
    @Test
    void terminalScopedLookupReturnsOnlyExactInternalIdentityAfterTrustCheck() {
        UUID terminal = UUID.randomUUID(), id = UUID.randomUUID();
        when(auth.requireActiveTerminalForSale("reader", merchant, store, terminal))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                user, merchant, store, MerchantRole.CASHIER));
        when(barcodes.findByMerchantIdAndBarcode(merchant, "0000123"))
            .thenReturn(Optional.of(new InternalCatalogBarcode(
                UUID.randomUUID(), merchant, id, "0000123", Instant.now())));
        when(products.findByIdAndMerchantIdAndActiveTrue(id, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(
                id, merchant, "SKU-X", "Elma", Instant.now())));

        var found = service.lookupForAttestedTerminal(
            "reader", merchant, store, terminal, "0000123");
        assertEquals(com.fac.pos.catalog.model.CatalogLookupStatus.FOUND, found.status());
        assertEquals("0000123", found.item().barcode());
        assertEquals("SKU-X", found.item().stockCode());
        assertEquals("Elma", found.item().description());
        verify(auth).requireActiveTerminalForSale("reader", merchant, store, terminal);
        verify(barcodes).findByMerchantIdAndBarcode(merchant, "0000123");
        verifyNoInteractions(audit);
    }

    @Test
    void internalNotFoundOrRetiredProductCannotBecomeZeroPriceOrUnknownProviderFallback() {
        UUID terminal = UUID.randomUUID(), id = UUID.randomUUID();
        when(auth.requireActiveTerminalForSale("reader", merchant, store, terminal))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                user, merchant, store, MerchantRole.CASHIER));
        var missing = service.lookupForAttestedTerminal(
            "reader", merchant, store, terminal, "NOTTHERE");
        assertEquals(com.fac.pos.catalog.model.CatalogLookupStatus.NOT_FOUND, missing.status());
        assertNull(missing.item());
        when(barcodes.findByMerchantIdAndBarcode(merchant, "0000799"))
            .thenReturn(Optional.of(new InternalCatalogBarcode(
                UUID.randomUUID(), merchant, id, "0000799", Instant.now())));
        var retired = service.lookupForAttestedTerminal(
            "reader", merchant, store, terminal, "0000799");
        assertEquals(com.fac.pos.catalog.model.CatalogLookupStatus.NOT_FOUND, retired.status());
        assertNull(retired.item());
        verifyNoInteractions(audit);
    }

    @Test
    void untrustedTerminalCrossStoreOrAuditorCannotReadAnInternalBarcode() {
        UUID terminal = UUID.randomUUID();
        for (String deniedActor : new String[] {"reader", "foreign-merchant", "auditor"}) {
            when(auth.requireActiveTerminalForSale(
                deniedActor, merchant, store, terminal))
                .thenThrow(new AccessDeniedException("denied"));
            assertThrows(AccessDeniedException.class, () ->
                service.lookupForAttestedTerminal(
                    deniedActor, merchant, store, terminal, "0000123"));
        }
        assertThrows(IllegalArgumentException.class, () ->
            service.lookupForAttestedTerminal("reader", merchant, store, terminal, " 0000123"));
        assertThrows(IllegalArgumentException.class, () ->
            service.lookupForAttestedTerminal("reader", merchant, store, terminal, "000\\n123"));
        verifyNoInteractions(products, barcodes, audit);
    }

    @Test
    void terminalSearchReturnsBoundedExistingMerchantIdentityOnlyAfterAttestation() {
        UUID terminal = UUID.randomUUID(), id = UUID.randomUUID();
        when(auth.requireActiveTerminalForSale("reader", merchant, store, terminal))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                user, merchant, store, MerchantRole.CASHIER));
        var product = new InternalCatalogProduct(
            id, merchant, "SKU-APPLE", "Elma", Instant.now());
        when(products.searchActiveMerchantIdentity(
            eq(merchant), eq("Elma"), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(
                List.of(product), PageRequest.of(0, 20), false));
        when(barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(
            eq(merchant), eq(List.of(id)), eq(PageRequest.of(0, 201))))
            .thenReturn(List.of(new InternalCatalogBarcode(
                UUID.randomUUID(), merchant, id, "000123", Instant.now())));
        var result = service.searchForAttestedTerminal(
            "reader", merchant, store, terminal, "Elma", 0, 20);
        assertEquals(merchant, result.merchantId());
        assertEquals(store, result.storeId());
        assertEquals(1, result.products().size());
        assertFalse(result.hasNext());
        assertEquals("SKU-APPLE", result.products().getFirst().sku());
        assertEquals(List.of("000123"), result.products().getFirst().barcodes());
        assertEquals(4, InternalCatalogMasterService.ListedProduct.class
            .getRecordComponents().length);
        verify(auth).requireActiveTerminalForSale("reader", merchant, store, terminal);
        verify(products).searchActiveMerchantIdentity(
            eq(merchant), eq("Elma"), any(Pageable.class));
        verifyNoInteractions(audit);
    }

    @Test
    void managerAndTerminalKeepLastPageRowsButNeverAdvertiseAnInvalidNextPage() {
        UUID terminal = UUID.randomUUID(), id = UUID.randomUUID();
        when(auth.requireActiveTerminalForSale("reader", merchant, store, terminal))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                user, merchant, store, MerchantRole.CASHIER));
        var product = new InternalCatalogProduct(
            id, merchant, "SKU-APPLE", "Elma", Instant.now());
        when(products.searchActiveMerchantIdentity(
            eq(merchant), eq("Elma"), any(Pageable.class)))
            .thenAnswer(invocation -> new SliceImpl<>(List.of(product),
                invocation.getArgument(2, Pageable.class), true));
        when(barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(
            eq(merchant), eq(List.of(id)), eq(PageRequest.of(0, 201))))
            .thenReturn(List.of(new InternalCatalogBarcode(
                UUID.randomUUID(), merchant, id, "000123", Instant.now())));

        for (int page : new int[] {999, 1000}) {
            var managerPage = service.listProducts(
                "owner", merchant, store, page, 1, "Elma");
            var terminalPage = service.searchForAttestedTerminal(
                "reader", merchant, store, terminal, "Elma", page, 1);
            assertEquals(page, managerPage.page());
            assertEquals(page < 1000, managerPage.hasNext());
            assertEquals(managerPage, terminalPage);
            assertEquals(1, managerPage.products().size());
            assertEquals(id, managerPage.products().getFirst().id());
            assertEquals(List.of("000123"), managerPage.products().getFirst().barcodes());
        }
        verify(auth, times(2)).requireStorePermission(
            "owner", merchant, store, PosPermission.MANAGE_CATALOG);
        verify(auth, times(2)).requireActiveTerminalForSale(
            "reader", merchant, store, terminal);
        verifyNoInteractions(audit);
    }

    @Test
    void unauthorizedOrInvalidTerminalSearchNeverReadsMerchantCatalog() {
        UUID terminal = UUID.randomUUID();
        when(auth.requireActiveTerminalForSale("foreign", merchant, store, terminal))
            .thenThrow(new AccessDeniedException("untrusted terminal"));
        assertThrows(AccessDeniedException.class, () ->
            service.searchForAttestedTerminal(
                "foreign", merchant, store, terminal, "Elma", 0, 20));
        for (String q : List.of("", "a", " Elma", "Elma ", "El\nma", "X".repeat(65))) {
            assertThrows(IllegalArgumentException.class, () ->
                service.searchForAttestedTerminal(
                    "reader", merchant, store, terminal, q, 0, 20));
        }
        for (int[] bounds : new int[][]{{-1, 20}, {1001, 20}, {0, 0}, {0, 21}}) {
            assertThrows(IllegalArgumentException.class, () ->
                service.searchForAttestedTerminal(
                    "reader", merchant, store, terminal, "Elma",
                    bounds[0], bounds[1]));
        }
        verifyNoInteractions(products, barcodes, audit);
    }


    @Test
    void terminalSearchNeverSilentlyTruncatesHistoricalOversizedBarcodeLists() {
        UUID terminal = UUID.randomUUID(), id = UUID.randomUUID();
        when(auth.requireActiveTerminalForSale("reader", merchant, store, terminal))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                user, merchant, store, MerchantRole.CASHIER));
        var product = new InternalCatalogProduct(id, merchant, "SKU", "Elma", Instant.now());
        when(products.searchActiveMerchantIdentity(eq(merchant), eq("Elma"), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(List.of(product), PageRequest.of(0, 20), false));
        var codes = java.util.stream.IntStream.range(0, 201)
            .mapToObj(i -> new InternalCatalogBarcode(
                UUID.randomUUID(), merchant, id, "ALIAS-" + i, Instant.now())).toList();
        when(barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(eq(merchant), eq(List.of(id)), eq(PageRequest.of(0, 201))))
            .thenReturn(codes.subList(0, 200), codes);
        var result = service.searchForAttestedTerminal("reader", merchant, store, terminal,
            "Elma", 0, 20);
        assertEquals(200, result.products().getFirst().barcodes().size());
        assertThrows(IllegalStateException.class, () ->
            service.searchForAttestedTerminal("reader", merchant, store, terminal, "Elma", 0, 20));
    }


    @Test
    void invalidPersistedLabelsNeverBecomeSuccessfulCatalogReads() {
        UUID terminal = UUID.randomUUID(), id = UUID.randomUUID();
        when(auth.requireActiveTerminalForSale("reader", merchant, store, terminal))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                user, merchant, store, MerchantRole.CASHIER));
        var alias = new InternalCatalogBarcode(
            UUID.randomUUID(), merchant, id, "000123", Instant.now());
        when(barcodes.findByMerchantIdAndBarcode(merchant, "000123"))
            .thenReturn(Optional.of(alias));
        when(barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(
            eq(merchant), eq(List.of(id)), eq(PageRequest.of(0, 201))))
            .thenReturn(List.of(alias));

        for (String label : List.of("Elma\tKutu", "Elma\u0080Kutu",
                "\u2003Elma", "El\ud800ma", "X".repeat(201))) {
            var historical = new InternalCatalogProduct(id, merchant, "SKU", label, Instant.now());
            when(products.findByIdAndMerchantIdAndActiveTrue(id, merchant))
                .thenReturn(Optional.of(historical));
            when(products.findByMerchantIdAndActiveTrue(eq(merchant), any(Pageable.class)))
                .thenReturn(new SliceImpl<>(List.of(historical)));
            when(products.searchActiveMerchantIdentity(eq(merchant), eq("SKU"), any(Pageable.class)))
                .thenReturn(new SliceImpl<>(List.of(historical)));

            assertThrows(IllegalStateException.class,
                () -> service.findByBarcode("reader", merchant, store, "000123"));
            assertThrows(IllegalStateException.class,
                () -> service.lookupForAttestedTerminal(
                    "reader", merchant, store, terminal, "000123"));
            assertThrows(IllegalStateException.class,
                () -> service.listProducts("owner", merchant, store, 0, 20));
            assertThrows(IllegalStateException.class,
                () -> service.searchForAttestedTerminal(
                    "reader", merchant, store, terminal, "SKU", 0, 20));
        }

        var valid = new InternalCatalogProduct(id, merchant, "SKU", "İncir 🍎", Instant.now());
        when(products.findByIdAndMerchantIdAndActiveTrue(id, merchant))
            .thenReturn(Optional.of(valid));
        when(products.findByMerchantIdAndActiveTrue(eq(merchant), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(List.of(valid)));
        when(products.searchActiveMerchantIdentity(eq(merchant), eq("SKU"), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(List.of(valid)));
        assertEquals("İncir 🍎", service.findByBarcode("reader", merchant, store, "000123")
            .orElseThrow().description());
        assertEquals("İncir 🍎", service.lookupForAttestedTerminal(
            "reader", merchant, store, terminal, "000123").item().description());
        assertEquals("İncir 🍎", service.listProducts("owner", merchant, store, 0, 20)
            .products().getFirst().description());
        assertEquals(List.of("000123"), service.searchForAttestedTerminal(
            "reader", merchant, store, terminal, "SKU", 0, 20)
            .products().getFirst().barcodes());
        verifyNoInteractions(audit);
        verify(products, never()).saveAndFlush(any());
        verify(barcodes, never()).saveAndFlush(any());
    }


    @Test
    void exactBarcodeLookupRejectsWrongRepositoryAliasBeforeProductRead() {
        UUID id = UUID.randomUUID();
        for (var invalid : List.of(
                new InternalCatalogBarcode(UUID.randomUUID(), UUID.randomUUID(), id,
                    "000123", Instant.now()),
                new InternalCatalogBarcode(UUID.randomUUID(), merchant, id,
                    "123", Instant.now()))) {
            when(barcodes.findByMerchantIdAndBarcode(merchant, "000123"))
                .thenReturn(Optional.of(invalid));
            assertThrows(IllegalStateException.class, () ->
                service.findByBarcode("reader", merchant, store, "000123"));
        }
        verifyNoInteractions(products, audit);
    }

    @Test
    void pointLookupFailsClosedOnForeignWrongInactiveOrMalformedProduct() {
        UUID terminal = UUID.randomUUID(), id = UUID.randomUUID();
        when(auth.requireActiveTerminalForSale("reader", merchant, store, terminal))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                user, merchant, store, MerchantRole.CASHIER));
        when(barcodes.findByMerchantIdAndBarcode(merchant, "000123"))
            .thenReturn(Optional.of(new InternalCatalogBarcode(
                UUID.randomUUID(), merchant, id, "000123", Instant.now())));
        var inactive = new InternalCatalogProduct(id, merchant, "SKU", "Product", Instant.now());
        inactive.disable(Instant.now());
        for (var invalid : List.of(
                new InternalCatalogProduct(UUID.randomUUID(), merchant, "SKU", "Product", Instant.now()),
                new InternalCatalogProduct(id, UUID.randomUUID(), "SKU", "Product", Instant.now()),
                new InternalCatalogProduct(id, merchant, "BAD SKU", "Product", Instant.now()),
                inactive)) {
            when(products.findByIdAndMerchantIdAndActiveTrue(id, merchant))
                .thenReturn(Optional.of(invalid));
            assertThrows(IllegalStateException.class, () ->
                service.lookupForAttestedTerminal("reader", merchant, store, terminal, "000123"));
        }
        when(products.findByIdAndMerchantIdAndActiveTrue(id, merchant))
            .thenReturn(Optional.empty());
        assertEquals(com.fac.pos.catalog.model.CatalogLookupStatus.NOT_FOUND,
            service.lookupForAttestedTerminal("reader", merchant, store, terminal, "000123").status());
        when(products.findByIdAndMerchantIdAndActiveTrue(id, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(id, merchant, "SKU-1", "Elma", Instant.now())));
        var found = service.lookupForAttestedTerminal("reader", merchant, store, terminal, "000123");
        assertEquals("000123", found.item().barcode());
        assertEquals("SKU-1", found.item().stockCode());
        verifyNoInteractions(audit);
    }

    @Test
    void listedIdentityRejectsMalformedSkuOrAliasWhileKeepingExactLeadingZeros() {
        UUID id = UUID.randomUUID();
        when(products.findByMerchantIdAndActiveTrue(eq(merchant), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(List.of(new InternalCatalogProduct(
                id, merchant, "BAD SKU", "Product", Instant.now())), PageRequest.of(0, 20), false));
        assertThrows(IllegalStateException.class, () ->
            service.listProducts("owner", merchant, store, 0, 20));
        verifyNoInteractions(barcodes, audit);
        when(products.findByMerchantIdAndActiveTrue(eq(merchant), any(Pageable.class)))
            .thenReturn(new SliceImpl<>(List.of(new InternalCatalogProduct(
                id, merchant, "SKU", "Product", Instant.now())), PageRequest.of(0, 20), false));
        when(barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(
            eq(merchant), eq(List.of(id)), eq(PageRequest.of(0, 201))))
            .thenReturn(List.of(new InternalCatalogBarcode(
                UUID.randomUUID(), merchant, id, "BAD CODE", Instant.now())));
        assertThrows(IllegalStateException.class, () ->
            service.listProducts("owner", merchant, store, 0, 20));
        when(barcodes.findByMerchantIdAndProductIdInOrderByBarcodeAsc(
            eq(merchant), eq(List.of(id)), eq(PageRequest.of(0, 201))))
            .thenReturn(List.of(new InternalCatalogBarcode(
                UUID.randomUUID(), merchant, id, "000123", Instant.now()),
                new InternalCatalogBarcode(UUID.randomUUID(), merchant, id, "123", Instant.now())));
        assertEquals(List.of("000123", "123"),
            service.listProducts("owner", merchant, store, 0, 20).products().getFirst().barcodes());
        verifyNoInteractions(audit);
    }

}
