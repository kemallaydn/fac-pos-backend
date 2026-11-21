package com.fac.pos.terminal.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.terminal.dto.response.EligibleTerminalResponse;
import com.fac.pos.terminal.service.EligibleTerminalService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;

class EligibleTerminalControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final EligibleTerminalService service = mock(EligibleTerminalService.class);
    private final EligibleTerminalController controller = new EligibleTerminalController(identity, service);
    private final Authentication authentication = mock(Authentication.class);
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();

    @Test
    void usesVerifiedServerPrincipalOnly() {
        when(identity.requireIdentityId(authentication)).thenReturn("trusted-user");
        var result = new EligibleTerminalResponse(List.of(
            new EligibleTerminalResponse.TerminalSummary(UUID.randomUUID(), "POS-1")));
        when(service.eligible("trusted-user", merchant, store)).thenReturn(result);
        assertSame(result, controller.eligible(authentication, merchant, store));
        verify(service).eligible("trusted-user", merchant, store);
        verifyNoMoreInteractions(service);
    }

    @Test
    void invalidSessionNeverCallsAnyTerminalQuery() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("verified token missing"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.eligible(authentication, merchant, store));
        verifyNoInteractions(service);
    }
}
