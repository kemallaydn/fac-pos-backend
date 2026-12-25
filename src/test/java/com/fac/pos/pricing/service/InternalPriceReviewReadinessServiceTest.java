package com.fac.pos.pricing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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
import com.fac.pos.pricing.service.InternalPriceReviewReadinessService.Blocker;
import com.fac.pos.pricing.service.InternalPriceReviewReadinessService.Status;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

/** Diagnostic-only: no approval, write, price or stock authority. */
class InternalPriceReviewReadinessServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID product = UUID.randomUUID();
    private final UUID draftId = UUID.randomUUID();
    private final UUID proposalId = UUID.randomUUID();
    private final UUID actorUser = UUID.randomUUID();

    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final InternalPriceReviewProposalRepository proposals =
        mock(InternalPriceReviewProposalRepository.class);
    private final InternalPriceDraftRepository drafts = mock(InternalPriceDraftRepository.class);
    private final InternalCatalogProductRepository products =
        mock(InternalCatalogProductRepository.class);
    private final InternalPriceReviewReadinessService service =
        new InternalPriceReviewReadinessService(auth, proposals, drafts, products);
    private final InternalPriceDraft draft =
        new InternalPriceDraft(draftId, merchant, store, product,
            "TRY", 2, 9_007_199_254_740_993L, Instant.now());

    private InternalPriceReviewProposal proposal(Instant start, Instant end) {
        return new InternalPriceReviewProposal(proposalId, merchant, store, draftId,
            4, 9_007_199_254_740_993L, "TRY", 2, "EA",
            TaxTreatment.INCLUDED, TaxRounding.HALF_UP, 2000,
            start, end, Instant.now());
    }

    @BeforeEach
    void fixture() {
        ReflectionTestUtils.setField(draft, "rowVersion", 4L);
        when(auth.requireStorePermission("owner", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actorUser, merchant, store, MerchantRole.OWNER));
        Instant now = Instant.now();
        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchant, store, InternalPriceReviewProposal.State.PROPOSED))
            .thenReturn(Optional.of(proposal(now.minusSeconds(3600), now.plusSeconds(3600))));
        when(drafts.findByIdAndMerchantIdAndStoreIdAndState(
                draftId, merchant, store, InternalPriceDraft.State.DRAFT))
            .thenReturn(Optional.of(draft));
        when(products.findByIdAndMerchantIdAndActiveTrue(product, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(product, merchant,
                "SKU-TEST", "Test Product", now)));
    }

    @Test
    void exactSnapshotIsStillBlockedForEveryIndependentUnverifiedPolicy() {
        var result = service.assess("owner", merchant, store, proposalId);
        assertEquals(Status.BLOCKED, result.status());
        assertTrue(result.snapshotMatchesCurrentDraft());
        assertEquals(proposalId, result.proposalId());
        assertEquals(java.util.List.of(
            Blocker.CURRENCY_POLICY_UNVERIFIED, Blocker.UNIT_DEFINITION_UNVERIFIED,
            Blocker.TAX_POLICY_UNVERIFIED, Blocker.ROUNDING_POLICY_UNVERIFIED,
            Blocker.VALIDITY_POLICY_UNVERIFIED), result.blockers());
        assertThrows(UnsupportedOperationException.class,
            () -> result.blockers().add(Blocker.DRAFT_SNAPSHOT_STALE));
        verify(proposals, never()).saveAndFlush(any());
        verify(drafts, never()).saveAndFlush(any());
    }

    @Test
    void changedDraftVersionFailsClosedEvenIfAmountRemainsTheSame() {
        ReflectionTestUtils.setField(draft, "rowVersion", 5L);
        var result = service.assess("owner", merchant, store, proposalId);
        assertEquals(Status.BLOCKED, result.status());
        assertFalse(result.snapshotMatchesCurrentDraft());
        assertTrue(result.blockers().contains(Blocker.DRAFT_SNAPSHOT_STALE));
        assertTrue(result.blockers().contains(Blocker.TAX_POLICY_UNVERIFIED));
    }

    @Test
    void expiredProposedWindowIsReportedButNeverBecomesEffective() {
        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchant, store, InternalPriceReviewProposal.State.PROPOSED))
            .thenReturn(Optional.of(proposal(Instant.parse("2025-01-01T00:00:00Z"),
                Instant.parse("2025-02-01T00:00:00Z"))));
        var result = service.assess("owner", merchant, store, proposalId);
        assertTrue(result.snapshotMatchesCurrentDraft());
        assertTrue(result.blockers().contains(Blocker.PROPOSED_WINDOW_NOT_CURRENT));
        assertEquals(Status.BLOCKED, result.status());
    }

    @Test
    void unauthorizedIdentityCannotProbeAnyProposalOrDraftStorage() {
        when(auth.requireStorePermission("cashier", merchant, store,
                PosPermission.MANAGE_CATALOG)).thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class,
            () -> service.assess("cashier", merchant, store, proposalId));
        verifyNoInteractions(proposals, drafts, products);
    }

    @Test
    void unknownProposalOrInactiveProductReturnsNoReadiness() {
        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchant, store, InternalPriceReviewProposal.State.PROPOSED))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class,
            () -> service.assess("owner", merchant, store, proposalId));
        verifyNoInteractions(drafts, products);
        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchant, store, InternalPriceReviewProposal.State.PROPOSED))
            .thenReturn(Optional.of(proposal(Instant.now().minusSeconds(30),
                Instant.now().plusSeconds(3600))));
        when(products.findByIdAndMerchantIdAndActiveTrue(product, merchant))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class,
            () -> service.assess("owner", merchant, store, proposalId));
    }

    @Test
    void malformedIdCannotReadAnyStorage() {
        assertThrows(IllegalArgumentException.class,
            () -> service.assess("owner", merchant, store, null));
        verifyNoInteractions(proposals, drafts, products);
    }

    @Test
    void inconsistentProposalOrDraftScopeCannotPublishReadiness() {
        Instant now = Instant.now();
        var foreignProposal = new InternalPriceReviewProposal(proposalId, UUID.randomUUID(), store, draftId,
            4, draft.getUnitPriceMinor(), "TRY", 2, "EA", TaxTreatment.INCLUDED,
            TaxRounding.HALF_UP, 2000, now.minusSeconds(1), now.plusSeconds(60), now);
        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchant, store, InternalPriceReviewProposal.State.PROPOSED))
            .thenReturn(Optional.of(foreignProposal));
        assertThrows(NoSuchElementException.class, () -> service.assess("owner", merchant, store, proposalId));
        verifyNoInteractions(drafts, products);

        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchant, store, InternalPriceReviewProposal.State.PROPOSED))
            .thenReturn(Optional.of(proposal(now.minusSeconds(1), now.plusSeconds(60))));
        var foreignDraft = new InternalPriceDraft(draftId, merchant, UUID.randomUUID(), product,
            "TRY", 2, draft.getUnitPriceMinor(), now);
        when(drafts.findByIdAndMerchantIdAndStoreIdAndState(draftId, merchant, store,
            InternalPriceDraft.State.DRAFT)).thenReturn(Optional.of(foreignDraft));
        assertThrows(NoSuchElementException.class, () -> service.assess("owner", merchant, store, proposalId));
        verifyNoInteractions(products);
    }

    @Test
    void wrongCatalogProductCannotPublishReadiness() {
        when(products.findByIdAndMerchantIdAndActiveTrue(product, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(UUID.randomUUID(), merchant,
                "OTHER", "Other", Instant.now())));
        assertThrows(NoSuchElementException.class, () -> service.assess("owner", merchant, store, proposalId));
    }
}
