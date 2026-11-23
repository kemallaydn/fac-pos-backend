package com.fac.pos.audit.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fac.pos.audit.dto.response.OwnerAuditHistoryResponse;
import com.fac.pos.audit.service.OwnerAuditHistoryService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;

class OwnerAuditHistoryControllerTest {
    private final CurrentPosIdentity identities = mock(CurrentPosIdentity.class);
    private final OwnerAuditHistoryService history = mock(OwnerAuditHistoryService.class);
    private final OwnerAuditHistoryController controller =
        new OwnerAuditHistoryController(identities, history);
    private final Authentication bearer = mock(Authentication.class);
    private final UUID merchantId = UUID.randomUUID();

    @Test
    void forwardsOnlyVerifiedBearerPrincipalAndReturnsUncacheableProjection() {
        var result = new OwnerAuditHistoryResponse(merchantId, List.of(), null, null);
        Instant beforeAt = Instant.parse("2026-11-23T10:00:00.123456Z");
        UUID beforeId = UUID.randomUUID();
        when(identities.requireIdentityId(bearer)).thenReturn("jwt-verified-owner");
        when(history.list("jwt-verified-owner", merchantId, beforeAt, beforeId, 15))
            .thenReturn(result);

        var response = controller.list(bearer, merchantId, beforeAt, beforeId, 15);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(result, response.getBody());
        assertTrue(response.getBody().events().isEmpty());
        verify(history).list("jwt-verified-owner", merchantId, beforeAt, beforeId, 15);

        clearInvocations(history);
        when(identities.requireIdentityId(bearer))
            .thenThrow(new AuthenticationCredentialsNotFoundException("No verified JWT"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.list(bearer, merchantId, null, null, 20));
        verifyNoInteractions(history);
    }

    @Test
    void auditProjectionIsDefensivelyImmutableAndHasNoSecretFields() {
        var mutable = new java.util.ArrayList<OwnerAuditHistoryResponse.Entry>();
        var result = new OwnerAuditHistoryResponse(merchantId, mutable, null, null);
        mutable.add(new OwnerAuditHistoryResponse.Entry(UUID.randomUUID(),
            "MEMBERSHIP_GRANTED", Instant.now(), null, UUID.randomUUID(), null, null));
        assertTrue(result.events().isEmpty(), "Mutating a source list cannot change audit results");
        assertThrows(UnsupportedOperationException.class,
            () -> result.events().add(new OwnerAuditHistoryResponse.Entry(
                UUID.randomUUID(), "STORE_ASSIGNED", Instant.now(), null,
                UUID.randomUUID(), null, null)));
        var fields = java.util.Arrays.stream(
            OwnerAuditHistoryResponse.Entry.class.getRecordComponents())
            .map(java.lang.reflect.RecordComponent::getName).toList();
        assertEquals(java.util.Set.of(
            "eventId", "action", "occurredAt", "actorUserId", "subjectId",
            "storeId", "terminalId"), java.util.Set.copyOf(fields));
    }
}
