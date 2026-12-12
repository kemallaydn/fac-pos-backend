package com.fac.pos.catalog.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.repository.InternalCatalogBarcodeRepository;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

class InternalCatalogProductMutationTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID actorUser = UUID.randomUUID();
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final InternalCatalogProductRepository products =
        mock(InternalCatalogProductRepository.class);
    private final InternalCatalogBarcodeRepository barcodes =
        mock(InternalCatalogBarcodeRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final InternalCatalogMasterService service =
        new InternalCatalogMasterService(authorization, products, barcodes, audit);
    private final InternalCatalogProduct product = new InternalCatalogProduct(
        productId, merchant, "SKU-1", "Elma", Instant.parse("2026-12-01T00:00:00Z"));

    @BeforeEach
    void productFixture() {
        ReflectionTestUtils.setField(product, "rowVersion", 4L);
        when(authorization.requireStorePermission("owner", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actorUser, merchant, store, MerchantRole.OWNER));
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.of(product));
        when(products.saveAndFlush(any(InternalCatalogProduct.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void renameTouchesOnlyDescriptionAndEmitsOpaqueAudit() {
        var result = service.renameDescription("owner", merchant, store,
            productId, 4L, "Kırmızı Elma");
        assertEquals("Kırmızı Elma", result.description());
        assertEquals("SKU-1", result.sku());
        assertEquals(productId, result.id());
        assertTrue(result.active());
        assertEquals(4, result.version()); // Mock persistence does not increment JPA @Version.
        assertEquals("Kırmızı Elma", product.getDescription());
        verify(products).saveAndFlush(product);
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actorUser),
            eq("INTERNAL_CATALOG_PRODUCT_UPDATED"), eq(productId), isNull());
        verifyNoInteractions(barcodes);
    }

    @Test
    void disableLeavesSkuAndProductIdentityUntouched() {
        var result = service.disableProduct("owner", merchant, store, productId, 4L);
        assertFalse(result.active());
        assertEquals("SKU-1", result.sku());
        assertEquals("Elma", result.description());
        assertEquals(4, result.version()); // Version increment verified on real PostgreSQL.
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actorUser),
            eq("INTERNAL_CATALOG_PRODUCT_DISABLED"), eq(productId), isNull());
        verifyNoInteractions(barcodes);
    }

    @Test
    void staleOrUnchangedMutationCannotSaveOrAudit() {
        assertThrows(OptimisticLockingFailureException.class,
            () -> service.renameDescription("owner", merchant, store,
                productId, 3L, "Başka Elma"));
        assertThrows(OptimisticLockingFailureException.class,
            () -> service.disableProduct("owner", merchant, store, productId, 5L));
        assertThrows(IllegalArgumentException.class,
            () -> service.renameDescription("owner", merchant, store,
                productId, 4L, "Elma"));
        verify(products, never()).saveAndFlush(any());
        verifyNoInteractions(audit, barcodes);
    }

    @Test
    void malformedInputRejectsBeforeAnyPermissionCheckOrDatabaseLookup() {
        assertThrows(IllegalArgumentException.class,
            () -> service.renameDescription("owner", merchant, store, null, 4L, "Elma"));
        assertThrows(IllegalArgumentException.class,
            () -> service.disableProduct("owner", merchant, store, productId, null));
        assertThrows(IllegalArgumentException.class,
            () -> service.disableProduct("owner", merchant, store, productId, -1L));
        assertThrows(IllegalArgumentException.class,
            () -> service.renameDescription("owner", merchant, store,
                productId, 4L, " Elma"));
        assertThrows(IllegalArgumentException.class,
            () -> service.renameDescription("owner", merchant, store,
                productId, 4L, "Elma\nBozuk"));
        for (String invalid : new String[]{"El\ud800ma", "El\udc00ma", "\udc00\ud800", "El\u0080ma"}) {
            assertThrows(IllegalArgumentException.class, () ->
                service.renameDescription("owner", merchant, store, productId, 4L, invalid));
        }
        assertEquals("Elma", product.getDescription());
        verifyNoInteractions(products, barcodes, audit);
        verifyNoInteractions(authorization);
    }

    @Test
    void forbiddenActorAndForeignTenantCannotTouchProductRepository() {
        when(authorization.requireStorePermission("cashier", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class,
            () -> service.renameDescription("cashier", merchant, store,
                productId, 4L, "Yeni Elma"));
        assertThrows(AccessDeniedException.class,
            () -> service.disableProduct("cashier", merchant, store, productId, 4L));
        verify(products, never()).findByIdAndMerchantIdAndActiveTrue(any(), any());
        verify(products, never()).saveAndFlush(any());
        verifyNoInteractions(audit);

        UUID foreignMerchant = UUID.randomUUID();
        UUID foreignStore = UUID.randomUUID();
        when(authorization.requireStorePermission("owner", foreignMerchant,
                foreignStore, PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("foreign store"));
        assertThrows(AccessDeniedException.class,
            () -> service.readAdminProduct("owner", foreignMerchant, foreignStore, productId));
        verify(products, never()).findByIdAndMerchantIdAndActiveTrue(
            productId, foreignMerchant);
    }

    @Test
    void noActiveProductCannotReadOrMutateAnotherTenant() {
        UUID missing = UUID.randomUUID();
        assertThrows(java.util.NoSuchElementException.class,
            () -> service.readAdminProduct("owner", merchant, store, missing));
        assertThrows(java.util.NoSuchElementException.class,
            () -> service.renameDescription("owner", merchant, store,
                missing, 0L, "Elma"));
        verify(products, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void auditErrorPropagatesAndDoesNotPretendMutationSucceeded() {
        doThrow(new IllegalStateException("audit offline")).when(audit)
            .record(any(), any(), any(), any(), anyString(), any(), any());
        assertThrows(IllegalStateException.class,
            () -> service.renameDescription("owner", merchant, store,
                productId, 4L, "Yeni Elma"));
        verify(products).saveAndFlush(product);
        // @Transactional rollback is proved by PostgreSQL integration; mocks are not DB transactions.
    }
    @Test
    void additionalBarcodeRequiresExactVersionAndAuditsOnlyOpaqueProductId() {
        when(barcodes.countByMerchantIdAndProductId(merchant, productId)).thenReturn(199L);
        var result = service.addBarcodeAlias("owner", merchant, store, productId, 4L, "0000012345");
        assertEquals(productId, result.id());
        assertEquals("SKU-1", result.sku());
        assertEquals("Elma", result.description());
        assertTrue(result.active());
        verify(products).saveAndFlush(product);
        verify(barcodes).saveAndFlush(argThat(alias ->
            alias.getMerchantId().equals(merchant) &&
            alias.getProductId().equals(productId) &&
            alias.getBarcode().equals("0000012345")));
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actorUser),
            eq("INTERNAL_CATALOG_BARCODE_ADDED"), eq(productId), isNull());
    }

    @Test
    void staleMalformedAndForeignBarcodeAliasesNeverWrite() {
        assertThrows(OptimisticLockingFailureException.class,
            () -> service.addBarcodeAlias("owner", merchant, store, productId, 3L, "007"));
        for (String invalid : new String[]{"", " 007", "A B", "007\\n", "0".repeat(65)}) {
            assertThrows(IllegalArgumentException.class,
                () -> service.addBarcodeAlias("owner", merchant, store, productId, 4L, invalid));
        }
        assertThrows(IllegalArgumentException.class,
            () -> service.addBarcodeAlias("owner", merchant, store, productId, -1L, "007"));
        assertThrows(IllegalArgumentException.class,
            () -> service.addBarcodeAlias("owner", merchant, store, null, 4L, "007"));
        verify(barcodes, never()).saveAndFlush(any());
        verify(products, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void cashierCannotAddAliasAndCannotReadMerchantProductBeforePermission() {
        when(authorization.requireStorePermission("cashier", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class,
            () -> service.addBarcodeAlias("cashier", merchant, store, productId, 4L, "ALIAS"));
        verify(products, never()).findByIdAndMerchantIdAndActiveTrue(any(), any());
        verifyNoInteractions(barcodes, audit);
    }


    @Test
    void aliasLimitRejectsBeforeAnyWriteOrAudit() {
        when(barcodes.countByMerchantIdAndProductId(merchant, productId)).thenReturn(200L, 201L);
        for (int i = 0; i < 2; i++) {
            assertThrows(InternalCatalogMasterService.BarcodeLimitReached.class,
                () -> service.addBarcodeAlias("owner", merchant, store, productId, 4L, "007"));
        }
        verify(barcodes, times(2)).countByMerchantIdAndProductId(merchant, productId);
        verify(barcodes, never()).saveAndFlush(any());
        verify(products, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

}
