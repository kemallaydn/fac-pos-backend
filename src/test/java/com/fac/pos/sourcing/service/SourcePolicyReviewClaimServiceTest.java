package com.fac.pos.sourcing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Status;
import com.fac.pos.sourcing.entity.SourcePolicyReviewClaim;
import com.fac.pos.sourcing.repository.SourcePolicyProposalRepository;
import com.fac.pos.sourcing.repository.SourcePolicyReviewClaimRepository;
import com.fac.pos.sourcing.repository.SourcePolicyReviewRevisionRepository;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class SourcePolicyReviewClaimServiceTest {
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final SourcePolicyProposalRepository proposals = mock(SourcePolicyProposalRepository.class);
    private final SourcePolicyReviewRevisionRepository revisions = mock(SourcePolicyReviewRevisionRepository.class);
    private final SourcePolicyReviewClaimRepository claims = mock(SourcePolicyReviewClaimRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final SourcePolicyReviewClaimService service = new SourcePolicyReviewClaimService(
        authorization, proposals, revisions, claims, audit);

    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID author = UUID.randomUUID();
    private final UUID reviewer = UUID.randomUUID();
    private final UUID proposalId = UUID.randomUUID();
    private final Instant start = Instant.parse("2027-01-01T00:00:00Z");
    private final Instant end = Instant.parse("2027-06-01T00:00:00Z");

    private SourcePolicyProposal candidate(UUID m, UUID s, UUID by, long version) {
        return new SourcePolicyProposal(proposalId, m, s, Capability.PRICE_QUOTE,
            SourceType.EXTERNAL, "erp_x", version, start, end, by, Instant.now());
    }

    private void authorized(MerchantRole role) {
        when(authorization.requireStorePermission("reviewer", merchant,
            store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(reviewer,
                merchant, store, role));
    }

    private void valid(long version) {
        authorized(MerchantRole.OWNER);
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(candidate(merchant, store, author, version)));
    }

    @Test void distinctOwnerRecordsOnlyUnverifiedClaimAndAtomicAudit() {
        valid(6);
        when(revisions.advance(merchant, store, Capability.PRICE_QUOTE, 0)).thenReturn(true);
        when(claims.saveAndFlush(any(SourcePolicyReviewClaim.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        var claim = service.recordUnverifiedReview("reviewer", merchant,
            store, proposalId, 6, 0, "CASE-REVIEW-000001");
        assertEquals(1, claim.reviewRevision());
        assertEquals(6, claim.proposalVersion());
        assertEquals(SourcePolicyReviewClaim.Status.UNVERIFIED_REVIEW_CLAIM, claim.status());
        assertEquals(SourcePolicyReviewClaimService.Verdict.NOT_APPROVED_NOT_ACTIVATABLE,
            claim.verdict());
        verify(revisions).advance(merchant, store, Capability.PRICE_QUOTE, 0);
        verify(audit).record(eq(merchant), eq(store), isNull(), eq(reviewer),
            eq("SOURCE_POLICY_REVIEW_CLAIMED"), eq(claim.id()), isNull());
    }

    @Test void sameProposerManagerAndCashierCannotClaim() {
        valid(1);
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(candidate(merchant, store, reviewer, 1)));
        assertThrows(AccessDeniedException.class, () -> service.recordUnverifiedReview(
            "reviewer", merchant, store, proposalId, 1, 0, "CASE-REVIEW-000001"));
        authorized(MerchantRole.MANAGER);
        assertThrows(AccessDeniedException.class, () -> service.recordUnverifiedReview(
            "reviewer", merchant, store, proposalId, 1, 0, "CASE-REVIEW-000001"));
        authorized(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () -> service.recordUnverifiedReview(
            "reviewer", merchant, store, proposalId, 1, 0, "CASE-REVIEW-000001"));
        verifyNoInteractions(revisions, claims, audit);
    }

    @Test void wrongCandidateVersionStoreOrMerchantFailsBeforeCas() {
        valid(4);
        assertThrows(IllegalStateException.class, () -> service.recordUnverifiedReview(
            "reviewer", merchant, store, proposalId, 5, 0, "CASE-REVIEW-000001"));
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(candidate(merchant, UUID.randomUUID(), author, 4)));
        assertThrows(IllegalStateException.class, () -> service.recordUnverifiedReview(
            "reviewer", merchant, store, proposalId, 4, 0, "CASE-REVIEW-000001"));
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(candidate(UUID.randomUUID(), store, author, 4)));
        assertThrows(IllegalStateException.class, () -> service.recordUnverifiedReview(
            "reviewer", merchant, store, proposalId, 4, 0, "CASE-REVIEW-000001"));
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () -> service.recordUnverifiedReview(
            "reviewer", merchant, store, proposalId, 4, 0, "CASE-REVIEW-000001"));
        verifyNoInteractions(revisions, claims, audit);
    }

    @Test void staleCasCannotWriteClaimOrAudit() {
        valid(1);
        when(revisions.advance(merchant, store, Capability.PRICE_QUOTE, 0)).thenReturn(false);
        assertThrows(IllegalStateException.class, () -> service.recordUnverifiedReview(
            "reviewer", merchant, store, proposalId, 1, 0, "CASE-REVIEW-000001"));
        verifyNoInteractions(claims, audit);
    }

    @Test void unsafeTrackingIdsAndOverflowRejectedBeforeRepositoryAccess() {
        for (String ticket : new String[]{"", "CASE-", "https://secret",
                "Bearer token", "CASE-lowercase", "CASE-123",
                "CASE-" + "A".repeat(41), null}) {
            assertThrows(IllegalArgumentException.class, () -> service.recordUnverifiedReview(
                "reviewer", merchant, store, proposalId, 1, 0, ticket));
        }
        for (long version : new long[]{-1L, Long.MIN_VALUE, SourcePolicyReviewClaim.MAX_REVISION, Long.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> service.recordUnverifiedReview(
                "reviewer", merchant, store, proposalId, 1, version, "CASE-REVIEW-000001"));
        }
        assertThrows(IllegalArgumentException.class, () -> service.recordUnverifiedReview(
            "reviewer", merchant, store, proposalId, 0, 0, "CASE-REVIEW-000001"));
        verifyNoInteractions(authorization, proposals, revisions, claims, audit);
    }

    @Test void readFiltersStoreAndRefusesForeignRepositoryRow() {
        authorized(MerchantRole.OWNER);
        UUID claimId = UUID.randomUUID();
        var foreign = new SourcePolicyReviewClaim(claimId, merchant,
            UUID.randomUUID(), Capability.INVENTORY, proposalId, 1, 1,
            reviewer, "CASE-REVIEW-000001", Instant.now());
        when(claims.findByIdAndMerchantIdAndStoreIdAndStatus(claimId,
            merchant, store, SourcePolicyReviewClaim.Status.UNVERIFIED_REVIEW_CLAIM))
            .thenReturn(Optional.of(foreign));
        assertThrows(IllegalStateException.class,
            () -> service.read("reviewer", merchant, store, claimId));
        when(claims.findByIdAndMerchantIdAndStoreIdAndStatus(claimId,
            merchant, store, SourcePolicyReviewClaim.Status.UNVERIFIED_REVIEW_CLAIM))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class,
            () -> service.read("reviewer", merchant, store, claimId));
    }
}
