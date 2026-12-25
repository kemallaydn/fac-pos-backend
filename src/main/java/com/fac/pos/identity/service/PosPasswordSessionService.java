package com.fac.pos.identity.service;

import com.aes.identitylogin.core.model.LocalMethodType;
import com.aes.identitylogin.core.model.LoginResult;
import com.aes.identitylogin.core.service.LogoutService;
import com.aes.identitylogin.local.model.PasswordLoginCommand;
import com.aes.identitylogin.local.service.LocalPasswordLoginService;
import com.fac.pos.identity.dto.response.PosPasswordLoginResponse;
import com.fac.pos.user.dto.response.CurrentUserResponse;
import com.fac.pos.user.service.PosUserService;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Narrow POS adapter around released identity-login 1.0.0. Registration,
 * OAuth, OTP and refresh web endpoints are never exposed by this adapter.
 * Only an active pre-provisioned POS user may receive an access token.
 */
@Service
public class PosPasswordSessionService {
    private final LocalPasswordLoginService passwords;
    private final PosUserService posUsers;
    private final LogoutService logout;
    private final PosLoginAttemptLimiter limiter;
    private final boolean enabled;

    public PosPasswordSessionService(
            LocalPasswordLoginService passwords,
            PosUserService posUsers,
            LogoutService logout,
            PosLoginAttemptLimiter limiter,
            @Value("${fac.pos.identity.password-login-enabled:false}") boolean enabled) {
        this.passwords = passwords;
        this.posUsers = posUsers;
        this.logout = logout;
        this.limiter = limiter;
        this.enabled = enabled;
    }

    public PosPasswordLoginResponse login(String email, String password,
                                           String userAgent, String remoteAddress) {
        if (!enabled) {
            // Explicit staging-only activation. Never invoke password verifier
            // or issue a session when disabled.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "POS password sign-in is disabled");
        }
        // First enforce atomic cross-instance account/source throttles.
        // No upstream credential verification or session issuance on 429/503.
        limiter.requireAllowed(email, remoteAddress);
        // The upstream component owns Argon2 verification, lockout and session
        // issuance. Platform is informational, not device trust evidence.
        var result = passwords.login(new PasswordLoginCommand(
            LocalMethodType.EMAIL, email, null, null, password, "ANDROID",
            safeUserAgent(userAgent), remoteAddress));

        if (result == null) throw unavailable();
        if (blank(result.sessionId())) {
            // No trustworthy session reference is available for cleanup.
            throw unavailable();
        }
        if (blank(result.identityId()) || !validAccessToken(result)
                || result.accessTokenExpiresAt() == null
                || !result.accessTokenExpiresAt().isAfter(Instant.now())) {
            revokeIssuedSession(result.sessionId());
            throw unavailable();
        }

        final CurrentUserResponse user;
        try {
            user = posUsers.requireActiveUser(result.identityId());
        } catch (AccessDeniedException denied) {
            // Upstream already issued a session: revoke session and refresh
            // family on failed POS admission before returning denial.
            revokeIssuedSession(result.sessionId());
            throw new AccessDeniedException("POS access denied");
        } catch (RuntimeException admissionFailure) {
            // A dependency outage must not leave a successfully issued POS
            // response or reveal raw identity/session details.
            revokeIssuedSession(result.sessionId());
            throw unavailable();
        }
        if (user == null || user.id() == null || !validDisplayName(user.displayName())) {
            revokeIssuedSession(result.sessionId());
            throw unavailable();
        }
        // Upstream creates a refresh token but it is NEVER returned to POS.
        // JWT lifetime comes from the identity-login starter configuration.
        return new PosPasswordLoginResponse(
            result.accessToken(), result.accessTokenExpiresAt(), user);
    }

    private void revokeIssuedSession(String sessionId) {
        try {
            logout.logoutCurrent(sessionId);
        } catch (RuntimeException cleanupFailure) {
            // Never return a token or raw cleanup details on revocation failure.
            throw unavailable();
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static boolean validAccessToken(LoginResult result) {
        String token = result.accessToken();
        return !blank(token) && token.length() <= 8192
            && token.chars().noneMatch(c -> Character.isWhitespace(c)
                || Character.isSpaceChar(c) || c == 0xfeff || Character.isISOControl(c));
    }

    private static boolean validDisplayName(String name) {
        return !blank(name) && name.length() <= 160;
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
            "POS sign-in unavailable");
    }

    private static String safeUserAgent(String userAgent) {
        if (userAgent == null) return "";
        return userAgent.replaceAll("[\\r\\n]", "").substring(0, Math.min(128,
            userAgent.replaceAll("[\\r\\n]", "").length()));
    }
}
