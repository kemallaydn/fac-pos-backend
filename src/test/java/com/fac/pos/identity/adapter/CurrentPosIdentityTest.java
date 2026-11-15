package com.fac.pos.identity.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.aes.identitylogin.security.LoginAuthenticationPrincipal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class CurrentPosIdentityTest {
    private final CurrentPosIdentity adapter = new CurrentPosIdentity();

    @Test
    void acceptsOnlyVerifiedLibraryPrincipal() {
        var principal = new LoginAuthenticationPrincipal(
            "identity-1", "session-1", "user", "PASSWORD", List.of());
        var authentication = new UsernamePasswordAuthenticationToken(
            principal, null, List.of());
        assertEquals("identity-1", adapter.requireIdentityId(authentication));
    }

    @Test
    void rejectsUnauthenticatedOrCallerControlledPrincipal() {
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> adapter.requireIdentityId(null));
        var unauthenticated = new UsernamePasswordAuthenticationToken("identity-1", "not verified");
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> adapter.requireIdentityId(unauthenticated));
        var fakeAuthenticated = new UsernamePasswordAuthenticationToken(
            "identity-1", null, List.of());
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> adapter.requireIdentityId(fakeAuthenticated));
    }

    @Test
    void rejectsBlankIdentityEvenIfLibraryType() {
        var principal = new LoginAuthenticationPrincipal(
            "", "session-1", "user", "PASSWORD", List.of());
        var authenticated = new UsernamePasswordAuthenticationToken(
            principal, null, List.of());
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> adapter.requireIdentityId(authenticated));
    }
}
