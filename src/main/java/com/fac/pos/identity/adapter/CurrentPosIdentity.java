package com.fac.pos.identity.adapter;

import com.aes.identitylogin.security.LoginAuthenticationPrincipal;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * Reads an authenticated identity from the shared library's verified principal.
 * Client-supplied identity ID headers/parameters are intentionally ignored.
 */
@Component
public class CurrentPosIdentity {
    public String requireSessionId(Authentication authentication) {
        requireIdentityId(authentication);
        LoginAuthenticationPrincipal principal = (LoginAuthenticationPrincipal) authentication.getPrincipal();
        if (principal.sessionId() == null || principal.sessionId().isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("A verified session is required");
        }
        return principal.sessionId();
    }

    public String requireIdentityId(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof LoginAuthenticationPrincipal principal)
                || principal.identityId() == null
                || principal.identityId().isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("A verified identity is required");
        }
        return principal.identityId();
    }
}
