package com.fac.pos.pricing.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.pricing.service.InternalPriceReviewReadinessService;
import com.fac.pos.pricing.service.InternalPriceReviewReadinessService.Assessment;
import com.fac.pos.pricing.service.InternalPriceReviewReadinessService.Blocker;
import com.fac.pos.pricing.service.InternalPriceReviewReadinessService.Status;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

/** HTTP cannot mutate, approve or return financial data. */
class InternalPriceReviewReadinessControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final InternalPriceReviewReadinessService service =
        mock(InternalPriceReviewReadinessService.class);
    private final InternalPriceReviewReadinessController controller =
        new InternalPriceReviewReadinessController(identity, service);
    private final Authentication auth = mock(Authentication.class);
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID review = UUID.randomUUID();

    @Test
    void returnsOnlyBlockedDiagnosticWithNoStore() {
        when(identity.requireIdentityId(auth)).thenReturn("owner");
        when(service.assess("owner", merchant, store, review))
            .thenReturn(new Assessment(review, Status.BLOCKED, true,
                List.of(Blocker.CURRENCY_POLICY_UNVERIFIED)));
        var response = controller.get(auth, review, merchant, store);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals("BLOCKED", response.getBody().status());
        assertTrue(response.getBody().snapshotMatchesCurrentDraft());
        assertEquals(List.of("CURRENCY_POLICY_UNVERIFIED"), response.getBody().blockers());
        verify(service).assess("owner", merchant, store, review);
    }

    @Test
    void sanitizesMissingScopeAndInvalidRequest() {
        when(identity.requireIdentityId(auth)).thenReturn("owner");
        when(service.assess("owner", merchant, store, review))
            .thenThrow(new NoSuchElementException("private draft UUID / table"));
        var missing = assertThrows(ResponseStatusException.class,
            () -> controller.get(auth, review, merchant, store));
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatusCode());
        assertFalse(missing.getReason().contains("private"));
        // Overwrite an existing throwing Mockito stub without invoking it.
        doThrow(new IllegalArgumentException("private JWT")).when(service)
            .assess("owner", merchant, store, review);
        var malformed = assertThrows(ResponseStatusException.class,
            () -> controller.get(auth, review, merchant, store));
        assertEquals(HttpStatus.BAD_REQUEST, malformed.getStatusCode());
        assertFalse(malformed.getReason().contains("private"));
    }
}
