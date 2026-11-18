package com.fac.pos.identity.controller;

import com.aes.identitylogin.core.exception.LoginKitException;
import com.aes.identitylogin.core.service.LogoutService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.identity.dto.request.PosPasswordLoginRequest;
import com.fac.pos.identity.dto.response.PosPasswordLoginResponse;
import com.fac.pos.identity.service.PosPasswordSessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * POS-specific admitted surface. Shared identity-login web controller remains
 * disabled: no self-registration, social login, password reset or OTP routes.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class PosPasswordSessionController {
    private final PosPasswordSessionService sessions;
    private final CurrentPosIdentity identity;
    private final LogoutService logout;

    public PosPasswordSessionController(
            PosPasswordSessionService sessions,
            CurrentPosIdentity identity,
            LogoutService logout) {
        this.sessions = sessions;
        this.identity = identity;
        this.logout = logout;
    }

    @PostMapping("/password-login")
    public ResponseEntity<PosPasswordLoginResponse> passwordLogin(
            @Valid @RequestBody PosPasswordLoginRequest body,
            HttpServletRequest request) {
        // Never trust X-Forwarded-For from an unverified client. The ingress
        // may separately normalize the actual remote IP when trusted.
        var result = sessions.login(
            body.email(), body.password(),
            request.getHeader("User-Agent"), request.getRemoteAddr());
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .header(HttpHeaders.PRAGMA, "no-cache")
            .body(result);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(Authentication authentication) {
        logout.logoutCurrent(identity.requireSessionId(authentication));
    }

    /** Avoid upstream credential error details and account enumeration. */
    @ExceptionHandler(LoginKitException.class)
    public ResponseEntity<Void> invalidCredentials(LoginKitException ignored) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
}
