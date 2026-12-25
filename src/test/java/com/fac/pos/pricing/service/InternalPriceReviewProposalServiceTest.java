package com.fac.pos.pricing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.pricing.entity.InternalPriceDraft;
import com.fac.pos.pricing.entity.InternalPriceReviewProposal;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxRounding;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxTreatment;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
import com.fac.pos.pricing.repository.InternalPriceReviewProposalRepository;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

/** Unapproved source-only proposals. Pure mocks do NOT prove PostgreSQL rollback. */
class InternalPriceReviewProposalServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID product = UUID.randomUUID();
    private final UUID draftId = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final InternalPriceDraftRepository drafts = mock(InternalPriceDraftRepository.class);
    private final InternalCatalogProductRepository products = mock(InternalCatalogProductRepository.class);
    private final InternalPriceReviewProposalRepository proposals = mock(InternalPriceReviewProposalRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final InternalPriceReviewProposalService service =
        new InternalPriceReviewProposalService(authorization, drafts, products, proposals, audit);
    private final InternalPriceDraft draft = new InternalPriceDraft(draftId, merchant,
        store, product, "TRY", 2, 9_007_199_254_740_993L,
        Instant.parse("2026-12-01T00:00:00Z"));

    private InternalPriceReviewProposalService.ReviewTerms terms() {
        return new InternalPriceReviewProposalService.ReviewTerms("EA",
            TaxTreatment.INCLUDED, TaxRounding.HALF_EVEN, 2_000,
            Instant.parse("2027-01-01T00:00:00Z"),
            Instant.parse("2027-02-01T00:00:00Z"));
    }

    @BeforeEach
    void scopeFixture() {
        ReflectionTestUtils.setField(draft, "rowVersion", 4L);
        when(authorization.requireStorePermission("owner", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, store, MerchantRole.OWNER));
        when(drafts.findByIdAndMerchantIdAndStoreIdAndState(
                draftId, merchant, store, InternalPriceDraft.State.DRAFT))
            .thenReturn(Optional.of(draft));
        when(products.findByIdAndMerchantIdAndActiveTrue(product, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(product, merchant,
                "SKU-1", "Test", Instant.now())));
        when(proposals.saveAndFlush(any(InternalPriceReviewProposal.class)))
            .thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void snapshotsExactDraftVersionAndUnapprovedReviewFieldsAndAudits() {
        var review = service.propose("owner", merchant, store, draftId, 4, terms());
        assertEquals(InternalPriceReviewProposal.State.PROPOSED, review.state());
        assertEquals(draftId, review.draftId());
        assertEquals(4, review.draftVersion());
        assertEquals(9_007_199_254_740_993L, review.unitPriceMinor());
        assertEquals("TRY", review.currencyCode());
        assertEquals(2, review.minorDigits());
        assertEquals("EA", review.terms().unitCode());
        assertEquals(2_000, review.terms().taxBasisPoints());
        verify(proposals).saveAndFlush(any(InternalPriceReviewProposal.class));
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actor),
            eq("INTERNAL_PRICE_REVIEW_PROPOSED"), eq(review.id()), isNull());
    }

    @Test
    void staleDraftVersionAndMissingProductCannotCreateReview() {
        assertThrows(OptimisticLockingFailureException.class,
            () -> service.propose("owner", merchant, store, draftId, 3, terms()));
        when(products.findByIdAndMerchantIdAndActiveTrue(product, merchant))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class,
            () -> service.propose("owner", merchant, store, draftId, 4, terms()));
        verify(proposals, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void deniedCallerIsRejectedBeforeDraftOrProductRead() {
        when(authorization.requireStorePermission("cashier", merchant, store,
                PosPermission.MANAGE_CATALOG)).thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class,
            () -> service.propose("cashier", merchant, store, draftId, 4, terms()));
        assertThrows(AccessDeniedException.class,
            () -> service.readProposed("cashier", merchant, store, UUID.randomUUID()));
        verifyNoInteractions(drafts, products, proposals, audit);
    }

    @Test
    void invalidTermsAndIdentityCannotBeProposedOrPersisted() {
        var from = Instant.parse("2027-01-01T00:00:00Z");
        assertThrows(IllegalArgumentException.class, () -> new
            InternalPriceReviewProposalService.ReviewTerms("kg", TaxTreatment.INCLUDED,
                TaxRounding.DOWN, 0, from, from.plusSeconds(60)));
        assertThrows(IllegalArgumentException.class, () -> new
            InternalPriceReviewProposalService.ReviewTerms("EA", TaxTreatment.INCLUDED,
                TaxRounding.DOWN, 10_001, from, from.plusSeconds(60)));
        assertThrows(IllegalArgumentException.class, () -> new
            InternalPriceReviewProposalService.ReviewTerms("EA", TaxTreatment.INCLUDED,
                TaxRounding.DOWN, 0, from, from));
        assertThrows(IllegalArgumentException.class,
            () -> service.propose("owner", merchant, store, draftId, -1, terms()));
        assertThrows(IllegalArgumentException.class,
            () -> service.propose("owner", merchant, store, null, 0, terms()));
        assertThrows(IllegalArgumentException.class,
            () -> service.propose("owner", merchant, store, draftId, 4, null));
        verifyNoInteractions(drafts, products, proposals, audit);
    }

    @Test
    void historicalReadRemainsProposedEvenWhenDraftVersionLaterChanges() {
        var entry = new InternalPriceReviewProposal(UUID.randomUUID(), merchant,
            store, draftId, 4, 125, "TRY", 2, "EA", TaxTreatment.EXCLUDED,
            TaxRounding.HALF_UP, 2_000, terms().proposedValidFrom(),
            terms().proposedValidUntil(), Instant.now());
        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(
                entry.getId(), merchant, store, InternalPriceReviewProposal.State.PROPOSED))
            .thenReturn(Optional.of(entry));
        ReflectionTestUtils.setField(draft, "rowVersion", 5L);
        var read = service.readProposed("owner", merchant, store, entry.getId());
        assertEquals(4, read.draftVersion());
        assertEquals(125, read.unitPriceMinor());
        assertEquals(InternalPriceReviewProposal.State.PROPOSED, read.state());
        verify(proposals, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void inconsistentDraftOrProductCannotReachProposalPersistence() {
        for (String field : new String[]{"id","merchantId","storeId"}) {
            var prior = ReflectionTestUtils.getField(draft, field);
            ReflectionTestUtils.setField(draft, field, UUID.randomUUID());
            assertThrows(IllegalStateException.class, () -> service.propose("owner", merchant, store, draftId, 4, terms()));
            ReflectionTestUtils.setField(draft, field, prior);
        }
        var foreign = new InternalCatalogProduct(product, UUID.randomUUID(), "SKU-1", "Test", Instant.now());
        when(products.findByIdAndMerchantIdAndActiveTrue(product, merchant)).thenReturn(Optional.of(foreign));
        assertThrows(IllegalStateException.class, () -> service.propose("owner", merchant, store, draftId, 4, terms()));
        verify(proposals, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void incorrectSaveReadbackCannotBeAuditedAsProposal() {
        var entry = new InternalPriceReviewProposal(UUID.randomUUID(), merchant, store, draftId,
            4, 100, "TRY", 2, "EA", TaxTreatment.INCLUDED, TaxRounding.HALF_EVEN, 2000,
            terms().proposedValidFrom(), terms().proposedValidUntil(), Instant.now());
        when(proposals.saveAndFlush(any(InternalPriceReviewProposal.class))).thenReturn(entry);
        assertThrows(IllegalStateException.class, () -> service.propose("owner", merchant, store, draftId, 4, terms()));
        verifyNoInteractions(audit);
    }

    @Test
    void historicalProposalReadRequiresExactIdentityScopeAndValidTerms() {
        var entry = new InternalPriceReviewProposal(UUID.randomUUID(), merchant, store, draftId,
            4, 100, "TRY", 2, "EA", TaxTreatment.INCLUDED, TaxRounding.HALF_EVEN, 2000,
            terms().proposedValidFrom(), terms().proposedValidUntil(), Instant.now());
        UUID id = entry.getId();
        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(id, merchant, store,
            InternalPriceReviewProposal.State.PROPOSED)).thenReturn(Optional.of(entry));
        for (String field : new String[]{"id","merchantId","storeId"}) {
            var prior = ReflectionTestUtils.getField(entry, field);
            ReflectionTestUtils.setField(entry, field, UUID.randomUUID());
            assertThrows(IllegalStateException.class, () -> service.readProposed("owner", merchant, store, id));
            ReflectionTestUtils.setField(entry, field, prior);
        }
        ReflectionTestUtils.setField(entry, "taxBasisPoints", 10001);
        assertThrows(IllegalStateException.class, () -> service.readProposed("owner", merchant, store, id));
        verify(drafts, never()).findByIdAndMerchantIdAndStoreIdAndState(any(), any(), any(), any());
        verifyNoInteractions(audit);
    }

    @Test
    void auditExceptionIsNotConvertedToSuccessfulProposal() {
        doThrow(new IllegalStateException("audit unavailable")).when(audit)
            .record(any(), any(), any(), any(), anyString(), any(), any());
        assertThrows(IllegalStateException.class,
            () -> service.propose("owner", merchant, store, draftId, 4, terms()));
        verify(proposals).saveAndFlush(any(InternalPriceReviewProposal.class));
        // Real database transaction rollback covered by PostgreSQL integration test.
    }
}
