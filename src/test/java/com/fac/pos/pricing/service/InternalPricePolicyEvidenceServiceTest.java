package com.fac.pos.pricing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.pricing.entity.InternalPriceDraft;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Category;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Status;
import com.fac.pos.pricing.entity.InternalPriceReviewProposal;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxRounding;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxTreatment;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
import com.fac.pos.pricing.repository.InternalPricePolicyEvidenceSubmissionRepository;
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

/** Claim submission is not source validation, legal approval or price publication. */
class InternalPricePolicyEvidenceServiceTest {
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        product = UUID.randomUUID(), draftId = UUID.randomUUID(),
        proposalId = UUID.randomUUID(), actorId = UUID.randomUUID();
    private static final String DIGEST = "a".repeat(64);
    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final InternalPriceReviewProposalRepository proposals =
        mock(InternalPriceReviewProposalRepository.class);
    private final InternalPriceDraftRepository drafts = mock(InternalPriceDraftRepository.class);
    private final InternalCatalogProductRepository products =
        mock(InternalCatalogProductRepository.class);
    private final InternalPricePolicyEvidenceSubmissionRepository claims =
        mock(InternalPricePolicyEvidenceSubmissionRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final InternalPricePolicyEvidenceService service =
        new InternalPricePolicyEvidenceService(auth, proposals, drafts, products, claims, audit);

    private final InternalPriceDraft draft = new InternalPriceDraft(draftId, merchant,
        store, product, "TRY", 2, 9_007_199_254_740_993L, Instant.now());
    private InternalPriceReviewProposal proposal() {
        return new InternalPriceReviewProposal(proposalId, merchant, store, draftId,
            4, 9_007_199_254_740_993L, "TRY", 2, "EA",
            TaxTreatment.INCLUDED, TaxRounding.HALF_UP, 2_000,
            Instant.parse("2027-01-01T00:00:00Z"),
            Instant.parse("2027-02-01T00:00:00Z"), Instant.now());
    }

    @BeforeEach
    void fixture() {
        ReflectionTestUtils.setField(draft, "rowVersion", 4L);
        when(auth.requireStorePermission("manager", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actorId, merchant, store, MerchantRole.MANAGER));
        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchant, store, InternalPriceReviewProposal.State.PROPOSED))
            .thenReturn(Optional.of(proposal()));
        when(drafts.findByIdAndMerchantIdAndStoreIdAndState(
                draftId, merchant, store, InternalPriceDraft.State.DRAFT))
            .thenReturn(Optional.of(draft));
        when(products.findByIdAndMerchantIdAndActiveTrue(product, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(product, merchant,
                "SKU-ONE", "Product", Instant.now())));
        when(claims.saveAndFlush(any(InternalPricePolicyEvidenceSubmission.class)))
            .thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void submissionIsExactScopedUnverifiedAndAudited() {
        var receipt = service.submitClaim("manager", merchant, store,
            proposalId, Category.TAX, DIGEST);
        assertEquals(Status.SUBMITTED_UNVERIFIED, receipt.status());
        assertEquals(Category.TAX, receipt.category());
        assertEquals(4, receipt.draftVersion());
        assertEquals(DIGEST, receipt.evidenceFingerprint());
        assertEquals(actorId, receipt.submittedBy());
        verify(claims).saveAndFlush(any(InternalPricePolicyEvidenceSubmission.class));
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(actorId),
            eq("INTERNAL_PRICE_EVIDENCE_SUBMITTED"), eq(receipt.id()), isNull());
    }

    @Test
    void cashierCannotProbeSubmissionOrHistoricalRead() {
        when(auth.requireStorePermission("cashier", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class,
            () -> service.submitClaim("cashier", merchant, store,
                proposalId, Category.TAX, DIGEST));
        assertThrows(AccessDeniedException.class,
            () -> service.readClaim("cashier", merchant, store, UUID.randomUUID()));
        verifyNoInteractions(proposals, drafts, products, claims, audit);
    }

    @Test
    void staleVersionAndChangedAmountCannotSubmit() {
        ReflectionTestUtils.setField(draft, "rowVersion", 5L);
        assertThrows(OptimisticLockingFailureException.class,
            () -> service.submitClaim("manager", merchant, store,
                proposalId, Category.TAX, DIGEST));
        ReflectionTestUtils.setField(draft, "rowVersion", 4L);
        draft.revise(100L, Instant.now());
        assertThrows(OptimisticLockingFailureException.class,
            () -> service.submitClaim("manager", merchant, store,
                proposalId, Category.UNIT, DIGEST));
        verify(claims, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void invalidFingerprintOrCategoryFailsBeforeAnyRead() {
        for (String invalid : java.util.List.of("", "A".repeat(64),
                "f".repeat(63), "a".repeat(65), "x".repeat(64))) {
            assertThrows(IllegalArgumentException.class,
                () -> service.submitClaim("manager", merchant, store,
                    proposalId, Category.TAX, invalid));
        }
        assertThrows(IllegalArgumentException.class,
            () -> service.submitClaim("manager", merchant, store,
                proposalId, null, DIGEST));
        assertThrows(IllegalArgumentException.class,
            () -> service.submitClaim("manager", merchant, store,
                null, Category.TAX, DIGEST));
        verifyNoInteractions(proposals, drafts, products, claims, audit);
    }

    @Test
    void missingActiveProductAndProposalBlockSubmission() {
        when(products.findByIdAndMerchantIdAndActiveTrue(product, merchant))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class,
            () -> service.submitClaim("manager", merchant, store,
                proposalId, Category.TAX, DIGEST));
        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchant, store, InternalPriceReviewProposal.State.PROPOSED))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class,
            () -> service.submitClaim("manager", merchant, store,
                proposalId, Category.TAX, DIGEST));
        verify(claims, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void historicalClaimReadDoesNotMistakeDigestForApproval() {
        var entity = new InternalPricePolicyEvidenceSubmission(
            UUID.randomUUID(), merchant, store, proposalId, 4, Category.CURRENCY,
            DIGEST, actorId, Instant.now());
        when(claims.findByIdAndMerchantIdAndStoreIdAndStatus(
            entity.getId(), merchant, store, Status.SUBMITTED_UNVERIFIED))
            .thenReturn(Optional.of(entity));
        ReflectionTestUtils.setField(draft, "rowVersion", 6L);
        var receipt = service.readClaim("manager", merchant, store, entity.getId());
        assertEquals(Status.SUBMITTED_UNVERIFIED, receipt.status());
        assertEquals(Category.CURRENCY, receipt.category());
        verify(claims, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void auditFailurePropagatesForTransactionalDatabaseRollback() {
        doThrow(new IllegalStateException("audit failed")).when(audit)
            .record(any(), any(), any(), any(), anyString(), any(), any());
        assertThrows(IllegalStateException.class,
            () -> service.submitClaim("manager", merchant, store,
                proposalId, Category.TAX, DIGEST));
        verify(claims).saveAndFlush(any(InternalPricePolicyEvidenceSubmission.class));
    }

    @Test
    void foreignProposalCannotProduceClaim() {
        var foreign = new InternalPriceReviewProposal(proposalId, UUID.randomUUID(), store, draftId,
            4, draft.getUnitPriceMinor(), "TRY", 2, "EA", TaxTreatment.INCLUDED,
            TaxRounding.HALF_UP, 2_000, Instant.parse("2027-01-01T00:00:00Z"),
            Instant.parse("2027-02-01T00:00:00Z"), Instant.now());
        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchant, store, InternalPriceReviewProposal.State.PROPOSED))
            .thenReturn(Optional.of(foreign));
        assertThrows(NoSuchElementException.class, () -> service.submitClaim(
            "manager", merchant, store, proposalId, Category.TAX, DIGEST));
        verifyNoInteractions(drafts, products, claims, audit);
    }

    @Test
    void wrongPersistedClaimCannotBeAuditedOrReturned() {
        when(claims.saveAndFlush(any(InternalPricePolicyEvidenceSubmission.class)))
            .thenReturn(new InternalPricePolicyEvidenceSubmission(UUID.randomUUID(), merchant, store,
                proposalId, 4, Category.TAX, DIGEST, actorId, Instant.now()));
        assertThrows(IllegalStateException.class, () -> service.submitClaim(
            "manager", merchant, store, proposalId, Category.TAX, DIGEST));
        verifyNoInteractions(audit);
    }

    @Test
    void historicalClaimMustMatchExactImmutableProposalVersion() {
        UUID id = UUID.randomUUID();
        when(claims.findByIdAndMerchantIdAndStoreIdAndStatus(id, merchant, store, Status.SUBMITTED_UNVERIFIED))
            .thenReturn(Optional.of(new InternalPricePolicyEvidenceSubmission(id, merchant, store,
                proposalId, 3, Category.TAX, DIGEST, actorId, Instant.now())));
        assertThrows(NoSuchElementException.class, () -> service.readClaim("manager", merchant, store, id));
        verifyNoInteractions(drafts, products, audit);
    }
}
