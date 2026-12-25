package com.fac.pos.pricing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.pricing.entity.InternalPriceDraft;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

/** Pure B1.6 tests. DRAFT is not a live-price or financial capability. */
class InternalPriceDraftServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID draftId = UUID.randomUUID();
    private final UUID actorUser = UUID.randomUUID();
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final InternalCatalogProductRepository products =
        mock(InternalCatalogProductRepository.class);
    private final InternalPriceDraftRepository drafts =
        mock(InternalPriceDraftRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final InternalPriceDraftService service =
        new InternalPriceDraftService(authorization, products, drafts, audit);
    private final InternalPriceDraft draft =
        new InternalPriceDraft(draftId, merchant, store, productId,
            "TRY", 2, 12_000, Instant.parse("2026-12-01T00:00:00Z"));

    @BeforeEach
    void fixture() {
        ReflectionTestUtils.setField(draft, "rowVersion", 4L);
        when(authorization.requireStorePermission("owner", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actorUser, merchant, store, MerchantRole.OWNER));
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(
                productId, merchant, "SKU-1", "Elma", Instant.now())));
        when(drafts.findByIdAndMerchantIdAndStoreIdAndState(
                draftId, merchant, store, InternalPriceDraft.State.DRAFT))
            .thenReturn(Optional.of(draft));
        when(drafts.saveAndFlush(any(InternalPriceDraft.class)))
            .thenAnswer(call -> {
                InternalPriceDraft saved = call.getArgument(0);
                if (saved.getRowVersion() == null) {
                    ReflectionTestUtils.setField(saved, "rowVersion", 0L);
                } else {
                    ReflectionTestUtils.setField(saved, "rowVersion", saved.getRowVersion() + 1);
                }
                return saved;
            });
    }

    @Test
    void createRequiresExplicitCurrencyScaleAndScopedActiveProductAndAudit() {
        var created = service.createDraft("owner", merchant, store,
            productId, "TRY", 2, 12_000);
        assertEquals(merchant, created.merchantId());
        assertEquals(store, created.storeId());
        assertEquals(productId, created.productId());
        assertEquals("TRY", created.currencyCode());
        assertEquals(2, created.minorDigits());
        assertEquals(12_000L, created.unitPriceMinor());
        assertEquals(0L, created.version());
        assertEquals(InternalPriceDraft.State.DRAFT, created.state());
        verify(drafts).saveAndFlush(any(InternalPriceDraft.class));
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actorUser),
            eq("INTERNAL_PRICE_DRAFT_CREATED"), eq(created.id()), isNull());
    }

    @Test
    void revisionUsesOptimisticVersionButCannotRewriteScopeOrCurrency() {
        var updated = service.reviseDraft("owner", merchant, store,
            draftId, 4, 15_000);
        assertEquals(draftId, updated.id());
        assertEquals(15_000L, updated.unitPriceMinor());
        assertEquals("TRY", updated.currencyCode());
        assertEquals(2, updated.minorDigits());
        assertEquals(5L, updated.version());
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actorUser),
            eq("INTERNAL_PRICE_DRAFT_REVISED"), eq(draftId), isNull());
    }

    @Test
    void invalidExplicitCurrencyMinorUnitOrVersionNeverTouchesStorage() {
        for (String bad : new String[]{"", "try", "TRY-USD", "T1Y"}) {
            assertThrows(IllegalArgumentException.class, () ->
                service.createDraft("owner", merchant, store, productId, bad, 2, 100));
        }
        for (int digits : new int[]{-1, 4}) {
            assertThrows(IllegalArgumentException.class, () ->
                service.createDraft("owner", merchant, store, productId, "TRY", digits, 100));
        }
        for (long amount : new long[]{-10, 0}) {
            assertThrows(IllegalArgumentException.class, () ->
                service.createDraft("owner", merchant, store, productId, "TRY", 2, amount));
        }
        assertThrows(IllegalArgumentException.class, () ->
            service.createDraft("owner", merchant, store, null, "TRY", 2, 100));
        assertThrows(IllegalArgumentException.class, () ->
            service.reviseDraft("owner", merchant, store, draftId, -1, 100));
        assertThrows(IllegalArgumentException.class, () ->
            service.reviseDraft("owner", merchant, store, draftId, 4, 0));
        assertThrows(IllegalArgumentException.class, () ->
            service.readDraft("owner", merchant, store, null));
        verifyNoInteractions(audit);
        verify(drafts, never()).saveAndFlush(any());
        verify(drafts, never()).findByIdAndMerchantIdAndStoreIdAndState(
            any(), any(), any(), any());
    }

    @Test
    void staleAndUnchangedRevisionCannotSaveOrAudit() {
        assertThrows(OptimisticLockingFailureException.class, () ->
            service.reviseDraft("owner", merchant, store, draftId, 3, 15_000));
        assertThrows(IllegalArgumentException.class, () ->
            service.reviseDraft("owner", merchant, store, draftId, 4, 12_000));
        verify(drafts, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void deniedUserCannotProbeProductOrDraftData() {
        when(authorization.requireStorePermission("cashier", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("forbidden"));
        assertThrows(AccessDeniedException.class, () ->
            service.createDraft("cashier", merchant, store,
                productId, "TRY", 2, 100));
        assertThrows(AccessDeniedException.class, () ->
            service.readDraft("cashier", merchant, store, draftId));
        assertThrows(AccessDeniedException.class, () ->
            service.reviseDraft("cashier", merchant, store, draftId, 4, 100));
        verifyNoInteractions(audit);
        verify(drafts, never()).saveAndFlush(any());
        verify(drafts, never()).findByIdAndMerchantIdAndStoreIdAndState(
            any(), any(), any(), any());
        verify(products, never()).findByIdAndMerchantIdAndActiveTrue(any(), any());
    }

    @Test
    void unknownOrDisabledProductCannotGainDraftAuthority() {
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant))
            .thenReturn(Optional.empty());
        assertThrows(java.util.NoSuchElementException.class, () ->
            service.createDraft("owner", merchant, store,
                productId, "TRY", 2, 100));
        assertThrows(java.util.NoSuchElementException.class, () ->
            service.readDraft("owner", merchant, store, draftId));
        assertThrows(java.util.NoSuchElementException.class, () ->
            service.reviseDraft("owner", merchant, store, draftId, 4, 100));
        verify(drafts, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void wrongDraftScopeOrIdentityCannotReachProductStorageOrAudit() {
        for (String field : new String[]{"id", "merchantId", "storeId"}) {
            var original = ReflectionTestUtils.getField(draft, field);
            ReflectionTestUtils.setField(draft, field, UUID.randomUUID());
            assertThrows(IllegalStateException.class, () ->
                service.readDraft("owner", merchant, store, draftId));
            assertThrows(IllegalStateException.class, () ->
                service.reviseDraft("owner", merchant, store, draftId, 4, 15000));
            ReflectionTestUtils.setField(draft, field, original);
        }
        verifyNoInteractions(audit);
        verify(products, never()).findByIdAndMerchantIdAndActiveTrue(any(), any());
        verify(drafts, never()).saveAndFlush(any());
    }

    @Test
    void productCurrencyReadAndActiveProductAreExact() {
        when(drafts.findByMerchantIdAndStoreIdAndProductIdAndCurrencyCodeAndState(
                merchant, store, productId, "TRY", InternalPriceDraft.State.DRAFT))
            .thenReturn(Optional.of(draft));
        assertEquals(draftId, service.readDraftForProduct("owner", merchant, store, productId, "TRY").id());
        ReflectionTestUtils.setField(draft, "currencyCode", "USD");
        assertThrows(IllegalStateException.class, () ->
            service.readDraftForProduct("owner", merchant, store, productId, "TRY"));
        ReflectionTestUtils.setField(draft, "currencyCode", "TRY");
        ReflectionTestUtils.setField(draft, "productId", UUID.randomUUID());
        assertThrows(IllegalStateException.class, () ->
            service.readDraftForProduct("owner", merchant, store, productId, "TRY"));
        ReflectionTestUtils.setField(draft, "productId", productId);
        var foreign = new InternalCatalogProduct(productId, UUID.randomUUID(), "SKU-1", "Elma", Instant.now());
        when(products.findByIdAndMerchantIdAndActiveTrue(productId, merchant)).thenReturn(Optional.of(foreign));
        assertThrows(IllegalStateException.class, () -> service.readDraft("owner", merchant, store, draftId));
        verifyNoInteractions(audit);
    }

    @Test
    void mismatchedSaveAndFlushReceiptCannotBeAudited() {
        when(drafts.saveAndFlush(any(InternalPriceDraft.class))).thenReturn(draft);
        assertThrows(IllegalStateException.class, () ->
            service.createDraft("owner", merchant, store, productId, "TRY", 2, 12000));
        assertThrows(IllegalStateException.class, () ->
            service.reviseDraft("owner", merchant, store, draftId, 4, 15000));
        verifyNoInteractions(audit);
    }

    @Test
    void finalVersionIsReadableButCannotOverflow() {
        ReflectionTestUtils.setField(draft, "rowVersion", Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, service.readDraft("owner", merchant, store, draftId).version());
        assertThrows(OptimisticLockingFailureException.class, () ->
            service.reviseDraft("owner", merchant, store, draftId, Long.MAX_VALUE, 15000));
        assertEquals(12000, draft.getUnitPriceMinor());
        verifyNoInteractions(audit);
        verify(drafts, never()).saveAndFlush(any());
    }

    @Test
    void auditFailureCannotBeMisrepresentedAsSuccessfulDraft() {
        doThrow(new IllegalStateException("audit rejected")).when(audit)
            .record(any(), any(), any(), any(), anyString(), any(), any());
        assertThrows(IllegalStateException.class, () ->
            service.reviseDraft("owner", merchant, store, draftId, 4, 13_000));
        verify(drafts).saveAndFlush(draft);
        // Actual @Transactional rollback verified by Testcontainers.
    }
}
