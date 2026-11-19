package com.fac.pos.identity.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.aes.identitylogin.core.model.LoginResult;
import com.aes.identitylogin.core.service.LogoutService;
import com.aes.identitylogin.local.model.PasswordLoginCommand;
import com.aes.identitylogin.local.service.LocalPasswordLoginService;
import com.fac.pos.user.dto.response.CurrentUserResponse;
import com.fac.pos.user.service.PosUserService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

class PosPasswordSessionServiceTest {
    private final LocalPasswordLoginService upstream = mock(LocalPasswordLoginService.class);
    private final PosUserService users = mock(PosUserService.class);
    private final LogoutService logout = mock(LogoutService.class);
    private final PosLoginAttemptLimiter limiter = mock(PosLoginAttemptLimiter.class);
    private final UUID userId = UUID.randomUUID();

    private LoginResult upstreamResult() {
        return new LoginResult(
            "identity-A", "session-A", "masked", "EMAIL_PASSWORD",
            List.of(), "example-access", Instant.parse("2099-01-01T00:00:00Z"),
            "NEVER_RETURN_REFRESH", Instant.parse("2099-02-01T00:00:00Z"));
    }

    @Test
    void disabledGateDoesNotInvokePasswordVerifierOrIssueToken() {
        var service = new PosPasswordSessionService(upstream, users, logout, limiter, false);
        var error = assertThrows(ResponseStatusException.class,
            () -> service.login("user@example.test", "secret", "agent", "127.0.0.1"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        verifyNoInteractions(upstream, users, logout, limiter);
    }

    @Test
    void successfulProvisionedAccountReturnsOnlyShortLivedAccessTokenAndPosUser() {
        when(upstream.login(any())).thenReturn(upstreamResult());
        when(users.requireActiveUser("identity-A"))
            .thenReturn(new CurrentUserResponse(userId, "Allowed User"));
        var service = new PosPasswordSessionService(upstream, users, logout, limiter, true);
        var actual = service.login("user@example.test", "secret", "agent", "127.0.0.1");
        assertEquals(userId, actual.user().id());
        assertEquals("Allowed User", actual.user().displayName());
        assertEquals("example-access", actual.accessToken());
        assertEquals(Instant.parse("2099-01-01T00:00:00Z"), actual.accessTokenExpiresAt());
        assertEquals(3, actual.getClass().getRecordComponents().length,
            "Never expose refresh token, identity ID or session ID in response DTO");
        verifyNoInteractions(logout);
    }

    @Test
    void nonPosIdentityRevokesUpstreamSessionAndRefreshTokens() {
        when(upstream.login(any())).thenReturn(upstreamResult());
        when(users.requireActiveUser("identity-A"))
            .thenThrow(new AccessDeniedException("POS access denied"));
        var service = new PosPasswordSessionService(upstream, users, logout, limiter, true);
        assertThrows(AccessDeniedException.class,
            () -> service.login("user@example.test", "secret", "agent", "127.0.0.1"));
        verify(logout).logoutCurrent("session-A");
    }

    @Test
    void upstreamReceivesOnlyEmailPasswordAndRemoteConnectionMetadata() {
        when(upstream.login(any())).thenReturn(upstreamResult());
        when(users.requireActiveUser("identity-A"))
            .thenReturn(new CurrentUserResponse(userId, "Allowed User"));
        var service = new PosPasswordSessionService(upstream, users, logout, limiter, true);
        service.login("staff@example.test", "Secret123!", "test\r\nagent", "127.0.0.1");
        ArgumentCaptor<PasswordLoginCommand> cmd = ArgumentCaptor.forClass(PasswordLoginCommand.class);
        verify(upstream).login(cmd.capture());
        assertEquals("staff@example.test", cmd.getValue().email());
        assertEquals("Secret123!", cmd.getValue().password());
        assertEquals("127.0.0.1", cmd.getValue().ipAddress());
        assertEquals("testagent", cmd.getValue().userAgent());
        assertNull(cmd.getValue().phoneCountryCode());
        assertNull(cmd.getValue().phoneNumber());
    }
    @Test
    void blockedSourceDoesNotInvokePasswordVerifierOrCreateSession() {
        doThrow(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS))
            .when(limiter).requireAllowed("user@example.test", "127.0.0.1");
        var service = new PosPasswordSessionService(upstream, users, logout, limiter, true);
        var blocked = assertThrows(ResponseStatusException.class,
            () -> service.login("user@example.test", "wrong", "agent", "127.0.0.1"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getStatusCode());
        verifyNoInteractions(upstream, users, logout);
    }

    @Test
    void brokenThrottleDatabaseFailsClosedBeforePasswordVerification() {
        doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE))
            .when(limiter).requireAllowed("user@example.test", "127.0.0.1");
        var service = new PosPasswordSessionService(upstream, users, logout, limiter, true);
        assertThrows(ResponseStatusException.class,
            () -> service.login("user@example.test", "wrong", "agent", "127.0.0.1"));
        verifyNoInteractions(upstream, users, logout);
    }

}
