package com.fac.pos.catalog.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalCategoryProposal;
import com.fac.pos.catalog.entity.InternalCategoryReviewEvent;
import com.fac.pos.catalog.entity.InternalCategoryReviewEvent.Decision;
import com.fac.pos.catalog.repository.InternalCategoryProposalRepository;
import com.fac.pos.catalog.repository.InternalCategoryReviewEventRepository;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.security.access.AccessDeniedException;

class InternalCategoryOwnerReviewServiceTest {
    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final InternalCategoryProposalRepository categories =
        mock(InternalCategoryProposalRepository.class);
    private final InternalCategoryReviewEventRepository events =
        mock(InternalCategoryReviewEventRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final InternalCategoryOwnerReviewService service =
        new InternalCategoryOwnerReviewService(auth, categories, events, audit);

    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        categoryId = UUID.randomUUID(), reviewer = UUID.randomUUID(),
        maker = UUID.randomUUID(), request = UUID.randomUUID();
    private final Instant now = Instant.now();

    private void allowed(MerchantRole role, UUID actor) {
        when(auth.requireStorePermission("signed-owner", merchant, store,
            PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, store, role));
    }

    private InternalCategoryProposal draft(UUID tenant, UUID proposer) {
        return new InternalCategoryProposal(categoryId, tenant, store,
            "FOOD", "Food", proposer, now);
    }

    private void ready(MerchantRole role, UUID actor) {
        allowed(role, actor);
        when(categories.findByIdAndMerchantIdAndStatus(
            categoryId, merchant, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(draft(merchant, maker)));
    }

    private InternalCategoryReviewEvent event(UUID id, UUID tenant, UUID reviewerId,
            long version, Decision decision) {
        return new InternalCategoryReviewEvent(id, tenant, store,
            categoryId, reviewerId, version, decision, now);
    }

    @Test
    void ownerCreatesScopedReviewAndExactRequestReplayHasNoSecondAudit() {
        ready(MerchantRole.OWNER, reviewer);
        when(events.saveAndFlush(any(InternalCategoryReviewEvent.class)))
            .thenAnswer(inv -> inv.getArgument(0));
        var first = service.submit("signed-owner", merchant, store, categoryId,
            request, 0L, Decision.READY_FOR_FURTHER_VERIFICATION);
        assertFalse(first.replayed());
        assertEquals("1", first.review().version());
        assertEquals("REVIEW_ONLY_UNVERIFIED", first.review().status());
        assertEquals(request, first.review().requestId());
        verify(audit).record(merchant, store, null, reviewer,
            "INTERNAL_CATEGORY_REVIEW_RECORDED", request, null);
        var saved = mock(InternalCategoryReviewEvent.class);
        // Replays must match every attribute, including original store and actor.
        when(events.findByRequestIdAndMerchantId(request, merchant))
            .thenReturn(Optional.of(event(request, merchant, reviewer, 1L,
                Decision.READY_FOR_FURTHER_VERIFICATION)));
        var replay = service.submit("signed-owner", merchant, store, categoryId,
            request, 0L, Decision.READY_FOR_FURTHER_VERIFICATION);
        assertTrue(replay.replayed());
        assertEquals(first.review().version(), replay.review().version());
        verify(events, times(1)).saveAndFlush(any());
        verify(audit, times(1)).record(any(), any(), any(), any(), any(), any(), any());
        verifyNoInteractions(saved);
    }

    @Test
    void makerCheckerSeparationAndOwnerPermissionPrecedeEvidenceReads() {
        ready(MerchantRole.MANAGER, reviewer);
        assertThrows(AccessDeniedException.class, () ->
            service.submit("signed-owner", merchant, store, categoryId,
                request, 0L, Decision.NEEDS_REVISION));
        verifyNoInteractions(categories, events, audit);
        reset(auth, categories, events, audit);

        ready(MerchantRole.OWNER, maker);
        assertThrows(AccessDeniedException.class, () ->
            service.submit("signed-owner", merchant, store, categoryId,
                request, 0L, Decision.READY_FOR_FURTHER_VERIFICATION));
        verifyNoInteractions(events, audit);
    }

    @Test
    void invalidOrUnknownInputDoesNotIssueEvidenceReadOrWrite() {
        assertThrows(IllegalArgumentException.class, () ->
            service.submit("signed-owner", merchant, store, null,
                request, 0L, Decision.NEEDS_REVISION));
        assertThrows(IllegalArgumentException.class, () ->
            service.submit("signed-owner", merchant, store, categoryId,
                null, 0L, Decision.NEEDS_REVISION));
        assertThrows(IllegalArgumentException.class, () ->
            service.submit("signed-owner", merchant, store, categoryId,
                request, -1L, Decision.NEEDS_REVISION));
        assertThrows(IllegalArgumentException.class, () ->
            service.submit("signed-owner", merchant, store, categoryId,
                request, 1_000_000_000_000L, Decision.NEEDS_REVISION));
        assertThrows(IllegalArgumentException.class, () ->
            service.submit("signed-owner", merchant, store, categoryId,
                request, 0L, null));
        assertThrows(IllegalArgumentException.class, () ->
            service.list("signed-owner", merchant, store, categoryId, 1001, 20));
        verifyNoInteractions(auth, categories, events, audit);
        ready(MerchantRole.OWNER, reviewer);
        when(categories.findByIdAndMerchantIdAndStatus(
            categoryId, merchant, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () ->
            service.submit("signed-owner", merchant, store, categoryId,
                request, 0L, Decision.NEEDS_REVISION));
        verifyNoInteractions(events, audit);
    }

    @Test
    void staleVersionAndChangedOrMismatchedIdempotentRequestReturnConflict() {
        ready(MerchantRole.OWNER, reviewer);
        when(events.findTopByMerchantIdAndCategoryIdOrderByVersionDesc(merchant, categoryId))
            .thenReturn(Optional.of(event(UUID.randomUUID(), merchant, reviewer,
                2L, Decision.NEEDS_REVISION)));
        assertThrows(InternalCategoryOwnerReviewService.ReviewConflictException.class, () ->
            service.submit("signed-owner", merchant, store, categoryId,
                request, 0L, Decision.READY_FOR_FURTHER_VERIFICATION));

        when(events.findByRequestIdAndMerchantId(request, merchant))
            .thenReturn(Optional.of(event(request, merchant, reviewer,
                1L, Decision.READY_FOR_FURTHER_VERIFICATION)));
        assertThrows(InternalCategoryOwnerReviewService.ReviewConflictException.class, () ->
            service.submit("signed-owner", merchant, store, categoryId,
                request, 0L, Decision.NEEDS_REVISION));
        assertThrows(InternalCategoryOwnerReviewService.ReviewConflictException.class, () ->
            service.submit("signed-owner", merchant, store, categoryId,
                request, 1L, Decision.READY_FOR_FURTHER_VERIFICATION));
        verify(events, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void reviewReadIsManagerScopedBoundedNewestFirstAndNoActorLeak() {
        ready(MerchantRole.MANAGER, reviewer);
        var current = event(request, merchant, reviewer, 2L, Decision.NEEDS_REVISION);
        when(events.findByMerchantIdAndCategoryId(eq(merchant), eq(categoryId), any()))
            .thenReturn(new SliceImpl<>(List.of(current), PageRequest.of(0, 20), false));
        var result = service.list("signed-owner", merchant, store, categoryId, 0, 20);
        assertEquals(1, result.reviews().size());
        assertEquals("2", result.reviews().getFirst().version());
        assertEquals(Decision.NEEDS_REVISION, result.reviews().getFirst().decision());
        assertEquals("REVIEW_ONLY_UNVERIFIED", result.reviews().getFirst().status());
        assertEquals(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED,
            result.categoryStatus());
        verify(events).findByMerchantIdAndCategoryId(eq(merchant), eq(categoryId),
            argThat(p -> p.getSort().toString().contains("version: DESC")));
        when(events.findByMerchantIdAndCategoryId(eq(merchant), eq(categoryId), any()))
            .thenReturn(new SliceImpl<>(
                List.of(event(request, UUID.randomUUID(), reviewer, 1L, Decision.NEEDS_REVISION)),
                PageRequest.of(0, 20), false));
        assertThrows(IllegalStateException.class, () ->
            service.list("signed-owner", merchant, store, categoryId, 0, 20));
        verifyNoInteractions(audit);
    }

    @Test
    void reviewHistoryRetainsLastPageEvidenceButNeverAdvertisesPage1001() {
        ready(MerchantRole.MANAGER, reviewer);
        var current = event(request, merchant, reviewer, 2L, Decision.NEEDS_REVISION);
        for (int page : new int[] {999, 1000}) {
            for (boolean more : new boolean[] {true, false}) {
                var pageable = PageRequest.of(page, 1,
                    org.springframework.data.domain.Sort.by(
                        org.springframework.data.domain.Sort.Direction.DESC, "version"));
                when(events.findByMerchantIdAndCategoryId(merchant, categoryId, pageable))
                    .thenReturn(new SliceImpl<>(List.of(current), pageable, more));
                var result = service.list("signed-owner", merchant, store, categoryId, page, 1);
                assertEquals(merchant, result.merchantId());
                assertEquals(store, result.storeId());
                assertEquals(categoryId, result.categoryId());
                assertEquals(page, result.page());
                assertEquals(1, result.limit());
                assertEquals(page < 1000 && more, result.hasNext());
                assertEquals(InternalCategoryProposal.Status.PROPOSED_UNVERIFIED,
                    result.categoryStatus());
                assertEquals(1, result.reviews().size());
                assertEquals(request, result.reviews().getFirst().requestId());
                assertEquals("2", result.reviews().getFirst().version());
                assertEquals("REVIEW_ONLY_UNVERIFIED", result.reviews().getFirst().status());
            }
        }
        verify(auth, times(4)).requireStorePermission(
            "signed-owner", merchant, store, PosPermission.MANAGE_CATALOG);
        verifyNoInteractions(audit);
        verify(events, never()).saveAndFlush(any());
    }

    @Test
    void missingOrWrongMerchantCategoryFailsClosedAfterStoreAuth() {
        ready(MerchantRole.OWNER, reviewer);
        when(categories.findByIdAndMerchantIdAndStatus(
            categoryId, merchant, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.of(draft(UUID.randomUUID(), maker)));
        assertThrows(IllegalStateException.class, () ->
            service.list("signed-owner", merchant, store, categoryId, 0, 20));
        verifyNoInteractions(events, audit);
    }

    @Test
    void exactReceiptReadReturnsOnlyOriginalOwnerEvidenceWithoutWriting() {
        ready(MerchantRole.OWNER, reviewer);
        when(events.findByRequestIdAndMerchantIdAndStoreIdAndCategoryIdAndReviewerId(
            request, merchant, store, categoryId, reviewer))
            .thenReturn(Optional.of(event(request, merchant, reviewer, 3L, Decision.NEEDS_REVISION)));
        var result = service.getOwnReceipt("signed-owner", merchant, store, categoryId, request);
        assertEquals(request, result.requestId());
        assertEquals(store, result.storeId());
        assertEquals("3", result.version());
        assertEquals(Decision.NEEDS_REVISION, result.decision());
        assertEquals("REVIEW_ONLY_UNVERIFIED", result.status());
        verify(events).findByRequestIdAndMerchantIdAndStoreIdAndCategoryIdAndReviewerId(
            request, merchant, store, categoryId, reviewer);
        verifyNoMoreInteractions(events);
        verifyNoInteractions(audit);
    }

    @Test
    void exactReceiptReadRejectsInvalidInputAndNonOwnerBeforeEvidenceAccess() {
        assertThrows(IllegalArgumentException.class, () ->
            service.getOwnReceipt("signed-owner", merchant, store, categoryId, null));
        verifyNoInteractions(auth, categories, events, audit);
        ready(MerchantRole.MANAGER, reviewer);
        assertThrows(AccessDeniedException.class, () ->
            service.getOwnReceipt("signed-owner", merchant, store, categoryId, request));
        verifyNoInteractions(categories, events, audit);
        ready(MerchantRole.OWNER, maker);
        assertThrows(AccessDeniedException.class, () ->
            service.getOwnReceipt("signed-owner", merchant, store, categoryId, request));
        verifyNoInteractions(events, audit);
    }

    @Test
    void exactReceiptReadRejectsAbsentOrMismatchedEvidence() {
        ready(MerchantRole.OWNER, reviewer);
        when(events.findByRequestIdAndMerchantIdAndStoreIdAndCategoryIdAndReviewerId(
            request, merchant, store, categoryId, reviewer)).thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () ->
            service.getOwnReceipt("signed-owner", merchant, store, categoryId, request));
        when(events.findByRequestIdAndMerchantIdAndStoreIdAndCategoryIdAndReviewerId(
            request, merchant, store, categoryId, reviewer)).thenReturn(Optional.of(
                event(request, merchant, maker, 1L, Decision.NEEDS_REVISION)));
        assertThrows(IllegalStateException.class, () ->
            service.getOwnReceipt("signed-owner", merchant, store, categoryId, request));
        verify(events, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void readinessReturnsZeroThenLatestMerchantCategoryVersionWithoutWrites() {
        ready(MerchantRole.OWNER, reviewer);
        var initial = service.readiness("signed-owner", merchant, store, categoryId);
        assertEquals(merchant, initial.merchantId());
        assertEquals(store, initial.storeId());
        assertEquals(categoryId, initial.categoryId());
        assertEquals("0", initial.expectedVersion());
        assertEquals("REVIEW_ONLY_UNVERIFIED", initial.status());
        when(events.findTopByMerchantIdAndCategoryIdOrderByVersionDesc(merchant, categoryId))
            .thenReturn(Optional.of(new InternalCategoryReviewEvent(
                request, merchant, UUID.randomUUID(), categoryId, reviewer,
                999_999_999_999L, Decision.NEEDS_REVISION, now)));
        assertEquals("999999999999",
            service.readiness("signed-owner", merchant, store, categoryId).expectedVersion());
        verify(events, times(2)).findTopByMerchantIdAndCategoryIdOrderByVersionDesc(merchant, categoryId);
        verifyNoMoreInteractions(events);
        verifyNoInteractions(audit);
    }

    @Test
    void readinessDeniesManagerAndOwnProposalBeforeReadingVersion() {
        ready(MerchantRole.MANAGER, reviewer);
        assertThrows(AccessDeniedException.class, () ->
            service.readiness("signed-owner", merchant, store, categoryId));
        verifyNoInteractions(categories, events, audit);
        ready(MerchantRole.OWNER, maker);
        assertThrows(AccessDeniedException.class, () ->
            service.readiness("signed-owner", merchant, store, categoryId));
        verifyNoInteractions(events, audit);
    }

    @Test
    void readinessRejectsInvalidScopeDeniedStoreAndMissingProposal() {
        assertThrows(IllegalArgumentException.class, () ->
            service.readiness("signed-owner", merchant, store, null));
        verifyNoInteractions(auth, categories, events, audit);
        when(auth.requireStorePermission("signed-owner", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class, () ->
            service.readiness("signed-owner", merchant, store, categoryId));
        verifyNoInteractions(categories, events, audit);
        reset(auth);
        ready(MerchantRole.OWNER, reviewer);
        when(categories.findByIdAndMerchantIdAndStatus(
            categoryId, merchant, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED))
            .thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () ->
            service.readiness("signed-owner", merchant, store, categoryId));
        verifyNoInteractions(events, audit);
    }

    @Test
    void readinessRejectsExhaustedVersionAndForeignEvidence() {
        ready(MerchantRole.OWNER, reviewer);
        when(events.findTopByMerchantIdAndCategoryIdOrderByVersionDesc(merchant, categoryId))
            .thenReturn(Optional.of(event(request, merchant, reviewer,
                1_000_000_000_000L, Decision.NEEDS_REVISION)));
        assertThrows(InternalCategoryOwnerReviewService.ReviewConflictException.class, () ->
            service.readiness("signed-owner", merchant, store, categoryId));
        when(events.findTopByMerchantIdAndCategoryIdOrderByVersionDesc(merchant, categoryId))
            .thenReturn(Optional.of(event(request, UUID.randomUUID(), reviewer,
                1L, Decision.NEEDS_REVISION)));
        assertThrows(IllegalStateException.class, () ->
            service.readiness("signed-owner", merchant, store, categoryId));
        verify(events, times(2)).findTopByMerchantIdAndCategoryIdOrderByVersionDesc(merchant, categoryId);
        verifyNoMoreInteractions(events);
        verifyNoInteractions(audit);
    }


    @Test
    void wrongStoredReviewRequestNeverAuditedOrReturned() {
        ready(MerchantRole.OWNER, reviewer);
        when(events.saveAndFlush(any(InternalCategoryReviewEvent.class))).thenReturn(
            event(UUID.randomUUID(), merchant, reviewer, 1L, Decision.NEEDS_REVISION));
        assertThrows(IllegalStateException.class, () -> service.submit("signed-owner", merchant, store,
            categoryId, request, 0L, Decision.NEEDS_REVISION));
        verifyNoInteractions(audit);
    }

    @Test
    void wrongReplayRequestIdentityIsAConflictWithoutAudit() {
        ready(MerchantRole.OWNER, reviewer);
        when(events.findByRequestIdAndMerchantId(request, merchant)).thenReturn(
            Optional.of(event(UUID.randomUUID(), merchant, reviewer, 1L, Decision.NEEDS_REVISION)));
        assertThrows(InternalCategoryOwnerReviewService.ReviewConflictException.class, () ->
            service.submit("signed-owner", merchant, store, categoryId, request, 0L, Decision.NEEDS_REVISION));
        verify(events, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void malformedReviewPageBoundsOrderAndDuplicateRequestNeverPublish() {
        ready(MerchantRole.MANAGER, reviewer);
        var older = event(request, merchant, reviewer, 1L, Decision.NEEDS_REVISION);
        var newer = event(UUID.randomUUID(), merchant, reviewer, 2L, Decision.NEEDS_REVISION);
        var duplicate = event(request, merchant, reviewer, 2L, Decision.NEEDS_REVISION);
        for (var malformed : List.of(
                new SliceImpl<InternalCategoryReviewEvent>(List.of(), PageRequest.of(0, 2), true),
                new SliceImpl<>(List.of(newer), PageRequest.of(0, 2), true),
                new SliceImpl<>(List.of(older, newer), PageRequest.of(0, 2), false),
                new SliceImpl<>(List.of(duplicate, older), PageRequest.of(0, 2), false),
                new SliceImpl<>(List.of(newer, older, duplicate), PageRequest.of(0, 2), false))) {
            when(events.findByMerchantIdAndCategoryId(eq(merchant), eq(categoryId), any()))
                .thenReturn(malformed);
            assertThrows(IllegalStateException.class, () ->
                service.list("signed-owner", merchant, store, categoryId, 0, 2));
        }
        verifyNoInteractions(audit);
    }
}
