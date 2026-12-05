package com.fac.pos.sourcing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.SourceType;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Status;
import com.fac.pos.sourcing.repository.SourcePolicyProposalRepository;
import com.fac.pos.sourcing.service.SourcePolicyReadinessService.Finding;
import com.fac.pos.sourcing.service.SourcePolicyReadinessService.Verdict;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.security.access.AccessDeniedException;

class SourcePolicyReadinessServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final SourcePolicyProposalRepository proposals = mock(SourcePolicyProposalRepository.class);
    private final Instant now = Instant.parse("2027-02-01T00:00:00Z");
    private final Instant january = Instant.parse("2027-01-01T00:00:00Z");
    private final Instant march = Instant.parse("2027-03-01T00:00:00Z");
    private final SourcePolicyReadinessService service = new SourcePolicyReadinessService(
        authorization, proposals, Clock.fixed(now, ZoneOffset.UTC));

    private void authorize(MerchantRole role) {
        when(authorization.requireStorePermission(
            "owner", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                owner, merchant, store, role));
    }

    private SourcePolicyProposal candidate(UUID id, UUID merchantId, UUID storeId,
            Capability capability, SourceType sourceType, long version,
            Instant from, Instant until) {
        return new SourcePolicyProposal(id, merchantId, storeId, capability, sourceType,
            sourceType == SourceType.EXTERNAL ? "erp_x" : null,
            version, from, until, owner, now.minusSeconds(3600));
    }

    private void rows(SourcePolicyProposal target, List<SourcePolicyProposal> history,
            boolean hasNext) {
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            target.getId(), merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(target));
        when(proposals.findByMerchantIdAndStoreIdAndCapabilityAndStatus(
            eq(merchant), eq(store), eq(target.getCapability()),
            eq(Status.PROPOSED_UNVERIFIED), any()))
            .thenReturn(new SliceImpl<>(history, PageRequest.of(0,
                SourcePolicyReadinessService.MAX_SNAPSHOT), hasNext));
    }

    @Test void isolatedInternalCandidateIsStillNeverApprovedOrActive() {
        authorize(MerchantRole.OWNER);
        var one = candidate(UUID.randomUUID(), merchant, store,
            Capability.INVENTORY, SourceType.INTERNAL, 2, january, march);
        var adjacent = candidate(UUID.randomUUID(), merchant, store,
            Capability.INVENTORY, SourceType.INTERNAL, 1,
            march, march.plusSeconds(1000));
        rows(one, List.of(one, adjacent), false);

        var review = service.review("owner", merchant, store, one.getId());
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, review.verdict());
        assertTrue(review.completeHistory());
        assertEquals(List.of(Finding.HUMAN_APPROVAL_REQUIRED), review.findings());
        assertEquals(one.getId(), review.proposalId());
        assertEquals(Capability.INVENTORY, review.capability());
        verify(proposals).findByMerchantIdAndStoreIdAndCapabilityAndStatus(
            eq(merchant), eq(store), eq(Capability.INVENTORY),
            eq(Status.PROPOSED_UNVERIFIED), argThat(p -> p.getPageSize()
                == SourcePolicyReadinessService.MAX_SNAPSHOT));
    }

    @Test void overlappingProposalAndNewerVersionAreExplicitFindings() {
        authorize(MerchantRole.OWNER);
        var old = candidate(UUID.randomUUID(), merchant, store,
            Capability.PRICE_QUOTE, SourceType.INTERNAL, 1, january, march);
        var newer = candidate(UUID.randomUUID(), merchant, store,
            Capability.PRICE_QUOTE, SourceType.EXTERNAL, 2,
            now, march.plusSeconds(1000));
        rows(old, List.of(newer, old), false);
        var review = service.review("owner", merchant, store, old.getId());
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, review.verdict());
        assertTrue(review.findings().contains(Finding.OVERLAPPING_PROPOSAL_WINDOW));
        assertTrue(review.findings().contains(Finding.NEWER_PROPOSAL_VERSION_EXISTS));
        assertFalse(review.findings().contains(Finding.PROVIDER_READINESS_NOT_VERIFIED));
    }

    @Test void externalProviderAndFutureOrExpiredWindowNeverBecomeActive() {
        authorize(MerchantRole.OWNER);
        var future = candidate(UUID.randomUUID(), merchant, store,
            Capability.CATALOG_IDENTITY, SourceType.EXTERNAL, 1,
            now.plusSeconds(1), march);
        rows(future, List.of(future), false);
        var review = service.review("owner", merchant, store, future.getId());
        assertTrue(review.findings().contains(Finding.PROVIDER_READINESS_NOT_VERIFIED));
        assertTrue(review.findings().contains(Finding.EFFECTIVE_WINDOW_IN_FUTURE));
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, review.verdict());

        var expired = candidate(UUID.randomUUID(), merchant, store,
            Capability.CATALOG_IDENTITY, SourceType.INTERNAL, 2,
            january, now);
        rows(expired, List.of(expired), false);
        var reviewExpired = service.review("owner", merchant, store, expired.getId());
        assertTrue(reviewExpired.findings().contains(Finding.EFFECTIVE_WINDOW_EXPIRED));
        assertFalse(reviewExpired.findings().contains(Finding.EFFECTIVE_WINDOW_IN_FUTURE));
    }

    @Test void truncatedSnapshotCannotClaimCompleteAbsenceOfConflicts() {
        authorize(MerchantRole.OWNER);
        var target = candidate(UUID.randomUUID(), merchant, store,
            Capability.INVENTORY, SourceType.INTERNAL, 7, january, march);
        rows(target, List.of(target), true);
        var review = service.review("owner", merchant, store, target.getId());
        assertFalse(review.completeHistory());
        assertTrue(review.findings().contains(Finding.INCOMPLETE_HISTORY_SNAPSHOT));
        assertEquals(Verdict.NOT_APPROVED_NOT_ACTIVATABLE, review.verdict());
    }

    @Test void duplicatedCandidateVersionsOrUntrustedRowsAreNotSilentlyAccepted() {
        authorize(MerchantRole.OWNER);
        var target = candidate(UUID.randomUUID(), merchant, store,
            Capability.INVENTORY, SourceType.INTERNAL, 7, january, march);
        var duplicateRevision = candidate(UUID.randomUUID(), merchant, store,
            Capability.INVENTORY, SourceType.INTERNAL, 7, march, march.plusSeconds(200));
        rows(target, List.of(target, duplicateRevision), false);
        assertTrue(service.review("owner", merchant, store, target.getId())
            .findings().contains(Finding.DUPLICATE_PROPOSED_VERSION));

        var foreignStore = candidate(UUID.randomUUID(), merchant, UUID.randomUUID(),
            Capability.INVENTORY, SourceType.INTERNAL, 6, january, march);
        rows(target, List.of(target, foreignStore), false);
        assertThrows(IllegalStateException.class,
            () -> service.review("owner", merchant, store, target.getId()));
        var foreignCapability = candidate(UUID.randomUUID(), merchant, store,
            Capability.PRICE_QUOTE, SourceType.INTERNAL, 8, january, march);
        rows(target, List.of(target, foreignCapability), false);
        assertThrows(IllegalStateException.class,
            () -> service.review("owner", merchant, store, target.getId()));
    }

    @Test void completeSnapshotMissingTargetOrMismatchedIdFailsClosed() {
        authorize(MerchantRole.OWNER);
        var target = candidate(UUID.randomUUID(), merchant, store,
            Capability.INVENTORY, SourceType.INTERNAL, 1, january, march);
        rows(target, List.of(), false);
        assertThrows(IllegalStateException.class,
            () -> service.review("owner", merchant, store, target.getId()));
        var wrongId = candidate(UUID.randomUUID(), merchant, store,
            Capability.INVENTORY, SourceType.INTERNAL, 1, january, march);
        when(proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            target.getId(), merchant, store, Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(wrongId));
        assertThrows(IllegalStateException.class,
            () -> service.review("owner", merchant, store, target.getId()));
    }

    @Test void managerCashierAndInvalidInputsNeverReadCandidateHistory() {
        authorize(MerchantRole.MANAGER);
        assertThrows(AccessDeniedException.class, () ->
            service.review("owner", merchant, store, UUID.randomUUID()));
        authorize(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            service.review("owner", merchant, store, UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () ->
            service.review("owner", merchant, store, null));
        assertThrows(IllegalArgumentException.class, () ->
            service.review("owner", null, store, UUID.randomUUID()));
        verifyNoInteractions(proposals);
    }

    @Test void notFoundReturnsNoPolicyReport() {
        authorize(MerchantRole.OWNER);
        UUID missing = UUID.randomUUID();
        assertThrows(NoSuchElementException.class,
            () -> service.review("owner", merchant, store, missing));
        verify(proposals, never()).findByMerchantIdAndStoreIdAndCapabilityAndStatus(
            any(), any(), any(), any(), any());
    }
}
