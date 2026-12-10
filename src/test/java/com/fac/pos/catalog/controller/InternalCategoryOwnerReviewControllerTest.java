package com.fac.pos.catalog.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.catalog.entity.InternalCategoryProposal;
import com.fac.pos.catalog.entity.InternalCategoryReviewEvent.Decision;
import com.fac.pos.catalog.service.InternalCategoryOwnerReviewService;
import com.fac.pos.catalog.service.InternalCategoryOwnerReviewService.ReviewPage;
import com.fac.pos.catalog.service.InternalCategoryOwnerReviewService.ReviewReceipt;
import com.fac.pos.catalog.service.InternalCategoryOwnerReviewService.Submission;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

class InternalCategoryOwnerReviewControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final InternalCategoryOwnerReviewService service =
        mock(InternalCategoryOwnerReviewService.class);
    private final Authentication authentication = mock(Authentication.class);
    private final InternalCategoryOwnerReviewController controller =
        new InternalCategoryOwnerReviewController(identity, service);
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        category = UUID.randomUUID(), request = UUID.randomUUID();

    private Map<String, Object> valid() {
        return Map.of("merchantId", merchant.toString(), "storeId", store.toString(),
            "requestId", request.toString(), "expectedVersion", "0",
            "decision", "READY_FOR_FURTHER_VERIFICATION");
    }

    private ReviewReceipt receipt() {
        return new ReviewReceipt(request, merchant, store, category, "1",
            Decision.READY_FOR_FURTHER_VERIFICATION, "REVIEW_ONLY_UNVERIFIED",
            Instant.now());
    }

    @Test void newOwnerEvidenceAndExactReplayUseDifferentStatusesButNoStore() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.submit("owner", merchant, store, category, request, 0L,
            Decision.READY_FOR_FURTHER_VERIFICATION))
            .thenReturn(new Submission(receipt(), false))
            .thenReturn(new Submission(receipt(), true));
        var first = controller.submit(authentication, category, valid());
        var second = controller.submit(authentication, category, valid());
        assertEquals(201, first.getStatusCode().value());
        assertEquals(200, second.getStatusCode().value());
        assertEquals("no-store", first.getHeaders().getCacheControl());
        assertEquals("no-store", second.getHeaders().getCacheControl());
        assertEquals("REVIEW_ONLY_UNVERIFIED", second.getBody().review().status());
        assertTrue(second.getBody().replayed());
    }

    @Test void readPageIsOnlyUnverifiedImmutableEvidence() {
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        when(service.list("manager", merchant, store, category, 0, 20))
            .thenReturn(new ReviewPage(merchant, store, category,
                InternalCategoryProposal.Status.PROPOSED_UNVERIFIED,
                0, 20, false, List.of(receipt())));
        var response = controller.list(authentication, category, merchant, store, 0, 20);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals("REVIEW_ONLY_UNVERIFIED",
            response.getBody().reviews().getFirst().status());
    }

    @Test void malformedPostsAndPaginationAre400BeforeTrustOrDataAccess() {
        for (String version : List.of("-1", "01", "1.2", "1000000000000", "a")) {
            var body = new java.util.HashMap<>(valid());
            body.put("expectedVersion", version);
            var e = assertThrows(ResponseStatusException.class,
                () -> controller.submit(authentication, category, body));
            assertEquals(400, e.getStatusCode().value());
        }
        var injected = new java.util.HashMap<>(valid());
        injected.put("approved", Boolean.TRUE);
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.submit(authentication, category, injected))
            .getStatusCode().value());
        injected.remove("approved");
        injected.put("decision", "APPROVED");
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.submit(authentication, category, injected))
            .getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.list(authentication, category, merchant, store, 1001, 20))
            .getStatusCode().value());
        verifyNoInteractions(identity, service);
    }

    @Test void missingCategoryAndConflictsAreSanitizedAndDoNotExposeEvidence() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.submit("owner", merchant, store, category, request, 0L,
            Decision.READY_FOR_FURTHER_VERIFICATION))
            .thenThrow(new NoSuchElementException("private other tenant id"));
        var notFound = assertThrows(ResponseStatusException.class,
            () -> controller.submit(authentication, category, valid()));
        assertEquals(404, notFound.getStatusCode().value());
        assertFalse(notFound.getReason().contains("private"));
        doThrow(new InternalCategoryOwnerReviewService.ReviewConflictException())
            .when(service).submit("owner", merchant, store, category, request, 0L,
                Decision.READY_FOR_FURTHER_VERIFICATION);
        assertEquals(409, assertThrows(ResponseStatusException.class,
            () -> controller.submit(authentication, category, valid()))
            .getStatusCode().value());
        doThrow(mock(DataIntegrityViolationException.class))
            .when(service).submit("owner", merchant, store, category, request, 0L,
                Decision.READY_FOR_FURTHER_VERIFICATION);
        assertEquals(409, assertThrows(ResponseStatusException.class,
            () -> controller.submit(authentication, category, valid()))
            .getStatusCode().value());
    }

    @Test void deniedAndAnonymousCannotGetReviewHistoryOrWrite() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("anonymous"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.submit(authentication, category, valid()));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.list(authentication, category, merchant, store, 0, 20));
        verifyNoInteractions(service);
        reset(identity);
        when(identity.requireIdentityId(authentication)).thenReturn("manager");
        when(service.submit("manager", merchant, store, category, request, 0L,
            Decision.READY_FOR_FURTHER_VERIFICATION))
            .thenThrow(new AccessDeniedException("not owner"));
        assertThrows(AccessDeniedException.class,
            () -> controller.submit(authentication, category, valid()));
    }

    @Test void exactOwnReceiptUsesVerifiedActorAndNoStore() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.getOwnReceipt("owner", merchant, store, category, request))
            .thenReturn(receipt());
        var response = controller.ownReceipt(authentication, category, request, merchant, store);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(request, response.getBody().requestId());
        assertEquals("REVIEW_ONLY_UNVERIFIED", response.getBody().status());
        verify(service).getOwnReceipt("owner", merchant, store, category, request);
        verifyNoMoreInteractions(service);
    }

    @Test void exactReceiptMissingIsSanitizedAndAnonymousNeverReachesService() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("anonymous"));
        assertThrows(AuthenticationCredentialsNotFoundException.class, () ->
            controller.ownReceipt(authentication, category, request, merchant, store));
        verifyNoInteractions(service);
        reset(identity);
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.getOwnReceipt("owner", merchant, store, category, request))
            .thenThrow(new NoSuchElementException("private scope"));
        var missing = assertThrows(ResponseStatusException.class, () ->
            controller.ownReceipt(authentication, category, request, merchant, store));
        assertEquals(404, missing.getStatusCode().value());
        assertFalse(missing.getReason().contains("private"));
    }

    @Test
    void readinessReturnsScopedVersionAndNoStore() {
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.readiness("owner", merchant, store, category)).thenReturn(
            new InternalCategoryOwnerReviewService.ReviewReadiness(
                merchant, store, category, "0", "REVIEW_ONLY_UNVERIFIED"));
        var response = controller.readiness(authentication, category, merchant, store);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(category, response.getBody().categoryId());
        assertEquals("0", response.getBody().expectedVersion());
        assertEquals("REVIEW_ONLY_UNVERIFIED", response.getBody().status());
        verify(service).readiness("owner", merchant, store, category);
        verifyNoMoreInteractions(service);
    }

    @Test
    void readinessDenialsAreNotConvertedToSuccessOrLeaked() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("anonymous"));
        assertThrows(AuthenticationCredentialsNotFoundException.class, () ->
            controller.readiness(authentication, category, merchant, store));
        verifyNoInteractions(service);
        reset(identity);
        when(identity.requireIdentityId(authentication)).thenReturn("owner");
        when(service.readiness("owner", merchant, store, category))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class, () ->
            controller.readiness(authentication, category, merchant, store));
        doThrow(new NoSuchElementException("private evidence"))
            .when(service).readiness("owner", merchant, store, category);
        var missing = assertThrows(ResponseStatusException.class, () ->
            controller.readiness(authentication, category, merchant, store));
        assertEquals(404, missing.getStatusCode().value());
        assertFalse(missing.getReason().contains("private"));
        doThrow(new InternalCategoryOwnerReviewService.ReviewConflictException())
            .when(service).readiness("owner", merchant, store, category);
        assertEquals(409, assertThrows(ResponseStatusException.class, () ->
            controller.readiness(authentication, category, merchant, store))
            .getStatusCode().value());
    }

}
