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
import com.fac.pos.pricing.entity.InternalPricePolicyIntegrityFinding;
import com.fac.pos.pricing.entity.InternalPriceReviewProposal;
import com.fac.pos.pricing.model.BoundedEvidenceDigest;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxRounding;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxTreatment;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
import com.fac.pos.pricing.repository.InternalPricePolicyEvidenceSubmissionRepository;
import com.fac.pos.pricing.repository.InternalPricePolicyIntegrityFindingRepository;
import com.fac.pos.pricing.repository.InternalPriceReviewProposalRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

/** Owner-independent, source-only integrity; no legal or price verification. */
class InternalPricePolicyIntegrityServiceTest {
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        product = UUID.randomUUID(), draftId = UUID.randomUUID(),
        proposalId = UUID.randomUUID(), claimId = UUID.randomUUID(),
        submitter = UUID.randomUUID(), reviewer = UUID.randomUUID();
    private final byte[] bytes = "sample policy proof".getBytes(StandardCharsets.UTF_8);
    private final String fingerprint = BoundedEvidenceDigest.sha256(bytes);

    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final InternalPricePolicyEvidenceSubmissionRepository claims =
        mock(InternalPricePolicyEvidenceSubmissionRepository.class);
    private final InternalPriceReviewProposalRepository proposals =
        mock(InternalPriceReviewProposalRepository.class);
    private final InternalPriceDraftRepository drafts = mock(InternalPriceDraftRepository.class);
    private final InternalCatalogProductRepository products =
        mock(InternalCatalogProductRepository.class);
    private final InternalPricePolicyIntegrityFindingRepository findings =
        mock(InternalPricePolicyIntegrityFindingRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final InternalPricePolicyIntegrityService service =
        new InternalPricePolicyIntegrityService(
            auth, claims, proposals, drafts, products, findings, audit);

    private final InternalPriceDraft draft = new InternalPriceDraft(draftId, merchant,
        store, product, "TRY", 2, 9_007_199_254_740_993L, Instant.now());

    private InternalPriceReviewProposal proposal() {
        return new InternalPriceReviewProposal(proposalId, merchant, store, draftId,
            4, 9_007_199_254_740_993L, "TRY", 2, "EA",
            TaxTreatment.INCLUDED, TaxRounding.HALF_UP, 2000,
            Instant.parse("2027-01-01T00:00:00Z"),
            Instant.parse("2027-02-01T00:00:00Z"), Instant.now());
    }

    private InternalPricePolicyEvidenceSubmission claim(String fp) {
        return new InternalPricePolicyEvidenceSubmission(claimId, merchant, store,
            proposalId, 4, Category.TAX, fp, submitter, Instant.now());
    }

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(draft, "rowVersion", 4L);
        when(auth.requireStorePermission("owner", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                reviewer, merchant, store, MerchantRole.OWNER));
        when(claims.findByIdAndMerchantIdAndStoreIdAndStatus(
                claimId, merchant, store, Status.SUBMITTED_UNVERIFIED))
            .thenReturn(Optional.of(claim(fingerprint)));
        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchant, store, InternalPriceReviewProposal.State.PROPOSED))
            .thenReturn(Optional.of(proposal()));
        when(drafts.findByIdAndMerchantIdAndStoreIdAndState(
                draftId, merchant, store, InternalPriceDraft.State.DRAFT))
            .thenReturn(Optional.of(draft));
        when(products.findByIdAndMerchantIdAndActiveTrue(product, merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(product, merchant,
                "SKU-INT", "Product", Instant.now())));
        when(findings.saveAndFlush(any(InternalPricePolicyIntegrityFinding.class)))
            .thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void ownerCanRecordEqualDigestButOnlyAsUnverifiedIntegrityAndAudit() {
        var result = service.checkClaim("owner", merchant, store, claimId, bytes);
        assertEquals(InternalPricePolicyIntegrityFinding.Status.INTEGRITY_ONLY, result.status());
        assertEquals(InternalPricePolicyIntegrityFinding.Outcome.MATCHED_UNVERIFIED, result.outcome());
        assertEquals(reviewer, result.reviewedBy());
        verify(findings).saveAndFlush(any(InternalPricePolicyIntegrityFinding.class));
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(reviewer),
            eq("INTERNAL_PRICE_INTEGRITY_CHECKED"), eq(result.id()), isNull());
    }

    @Test
    void nonmatchingContentsStillCreateAnUnapprovedMismatchFinding() {
        var result = service.checkClaim("owner", merchant, store, claimId,
            "not the same document".getBytes(StandardCharsets.UTF_8));
        assertEquals(InternalPricePolicyIntegrityFinding.Outcome.MISMATCH, result.outcome());
        assertEquals(InternalPricePolicyIntegrityFinding.Status.INTEGRITY_ONLY, result.status());
    }

    @Test
    void managerAndCashierNeverReadClaimBeforeRoleDenial() {
        when(auth.requireStorePermission("manager", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                submitter, merchant, store, MerchantRole.MANAGER));
        when(auth.requireStorePermission("cashier", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("not allowed"));
        assertThrows(AccessDeniedException.class,
            () -> service.checkClaim("manager", merchant, store, claimId, bytes));
        assertThrows(AccessDeniedException.class,
            () -> service.checkClaim("cashier", merchant, store, claimId, bytes));
        assertThrows(AccessDeniedException.class,
            () -> service.readFinding("manager", merchant, store, UUID.randomUUID()));
        verifyNoInteractions(claims, proposals, drafts, products, findings, audit);
    }

    @Test
    void ownerCannotReviewTheirOwnSubmittedClaim() {
        when(auth.requireStorePermission("submitter", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                submitter, merchant, store, MerchantRole.OWNER));
        assertThrows(AccessDeniedException.class,
            () -> service.checkClaim("submitter", merchant, store, claimId, bytes));
        verifyNoInteractions(proposals, drafts, products, findings, audit);
    }

    @Test
    void mismatchingActiveDraftVersionBlocksAnyFindingOrAudit() {
        ReflectionTestUtils.setField(draft, "rowVersion", 5L);
        assertThrows(OptimisticLockingFailureException.class,
            () -> service.checkClaim("owner", merchant, store, claimId, bytes));
        verifyNoInteractions(findings, audit);
    }

    @Test
    void missingClaimAndInactiveProductAreNotReviewed() {
        when(claims.findByIdAndMerchantIdAndStoreIdAndStatus(
                claimId, merchant, store, Status.SUBMITTED_UNVERIFIED))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class,
            () -> service.checkClaim("owner", merchant, store, claimId, bytes));
        verifyNoInteractions(proposals, drafts, products, findings, audit);
    }

    @Test
    void validationRejectsEmptyAndOversizeWithoutAnyDatabaseRead() {
        assertThrows(IllegalArgumentException.class,
            () -> service.checkClaim("owner", merchant, store, claimId, null));
        assertThrows(IllegalArgumentException.class,
            () -> service.checkClaim("owner", merchant, store, claimId, new byte[0]));
        assertThrows(IllegalArgumentException.class,
            () -> service.checkClaim("owner", merchant, store, null, bytes));
        assertThrows(IllegalArgumentException.class,
            () -> service.checkClaim("owner", merchant, store, claimId,
                new byte[BoundedEvidenceDigest.MAX_BYTES + 1]));
        verifyNoInteractions(claims, proposals, drafts, products, findings, audit);
    }

    @Test
    void auditFailurePropagatesToRealDatabaseTransaction() {
        doThrow(new IllegalStateException("audit down")).when(audit)
            .record(any(), any(), any(), any(), anyString(), any(), any());
        assertThrows(IllegalStateException.class,
            () -> service.checkClaim("owner", merchant, store, claimId, bytes));
        verify(findings).saveAndFlush(any(InternalPricePolicyIntegrityFinding.class));
    }

    @Test
    void foreignClaimBlocksAllAdditionalEvidenceReadsAndWrites() {
        var foreign = new InternalPricePolicyEvidenceSubmission(claimId, UUID.randomUUID(), store,
            proposalId, 4, Category.TAX, fingerprint, submitter, Instant.now());
        when(claims.findByIdAndMerchantIdAndStoreIdAndStatus(
                claimId, merchant, store, Status.SUBMITTED_UNVERIFIED)).thenReturn(Optional.of(foreign));
        assertThrows(NoSuchElementException.class,
            () -> service.checkClaim("owner", merchant, store, claimId, bytes));
        verifyNoInteractions(proposals, drafts, products, findings, audit);
    }

    @Test
    void inconsistentSavedFindingNeverAuditedOrReturned() {
        var foreign = new InternalPricePolicyIntegrityFinding(UUID.randomUUID(), merchant, store,
            claimId, fingerprint, fingerprint, submitter, reviewer,
            InternalPricePolicyIntegrityFinding.Outcome.MATCHED_UNVERIFIED, Instant.now());
        when(findings.saveAndFlush(any(InternalPricePolicyIntegrityFinding.class))).thenReturn(foreign);
        assertThrows(IllegalStateException.class,
            () -> service.checkClaim("owner", merchant, store, claimId, bytes));
        verifyNoInteractions(audit);
    }

    @Test
    void historicalFindingWithForeignScopeIsUnavailable() {
        UUID id = UUID.randomUUID();
        var foreign = new InternalPricePolicyIntegrityFinding(id, UUID.randomUUID(), store,
            claimId, fingerprint, fingerprint, submitter, reviewer,
            InternalPricePolicyIntegrityFinding.Outcome.MATCHED_UNVERIFIED, Instant.now());
        when(findings.findByIdAndMerchantIdAndStoreIdAndStatus(id, merchant, store,
                InternalPricePolicyIntegrityFinding.Status.INTEGRITY_ONLY)).thenReturn(Optional.of(foreign));
        assertThrows(NoSuchElementException.class, () -> service.readFinding("owner", merchant, store, id));
        verifyNoInteractions(claims, proposals, drafts, products, audit);
    }
}
