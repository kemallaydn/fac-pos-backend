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
        verifyNoInteractions(products, barcodes, audit);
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
}
