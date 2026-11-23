package com.fac.pos.authorization.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.authorization.dto.response.OperatorRosterResponse;
import com.fac.pos.authorization.service.OperatorRosterService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;

class OperatorRosterControllerTest {
    private final CurrentPosIdentity principal = mock(CurrentPosIdentity.class);
    private final OperatorRosterService service = mock(OperatorRosterService.class);
    private final OperatorRosterController controller = new OperatorRosterController(principal, service);
    private final Authentication token = mock(Authentication.class);
    private final UUID merchant = UUID.randomUUID();

    @Test
    void verifiedCallerOnlyAndNoStoreOrTargetCanImpersonateOwner() {
        var roster = new OperatorRosterResponse(merchant, List.of(), null);
        when(principal.requireIdentityId(token)).thenReturn("verified-owner");
        when(service.list("verified-owner", merchant, null, 20)).thenReturn(roster);
        var reply = controller.list(token, merchant, null, 20);
        assertEquals(HttpStatus.OK, reply.getStatusCode());
        assertEquals(roster, reply.getBody());
        assertEquals("no-store", reply.getHeaders().getCacheControl());
        verify(service).list("verified-owner", merchant, null, 20);

        clearInvocations(service);
        when(principal.requireIdentityId(token))
            .thenThrow(new AuthenticationCredentialsNotFoundException("no JWT"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.list(token, merchant, UUID.randomUUID(), 2));
        verifyNoInteractions(service);
    }
}
