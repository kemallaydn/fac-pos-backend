package com.fac.pos.synchronization.service;

import com.aes.identitylogin.core.port.LoginSessionStore;
import com.aes.identitylogin.core.port.TokenService;
import com.aes.identitylogin.security.LoginAuthenticationPrincipal;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

/**
 * Dormant internal verifier of independently supplied access tokens.
 * Verifies the token again on each call; never stores tokens or issues sessions.
 * Active token verification is not password reauthentication or approval authority.
 */
final class IdentityLoginReviewTokenVerifier {
    private final TokenService tokens;
    private final LoginSessionStore sessions;
    private final ReconciliationReviewSessionAdmission.ActiveSessionVerifier active;
    private final Clock clock;

    IdentityLoginReviewTokenVerifier(TokenService tokens,LoginSessionStore sessions,
            ReconciliationReviewSessionAdmission.ActiveSessionVerifier active,Clock clock) {
        this.tokens=Objects.requireNonNull(tokens);
        this.sessions=Objects.requireNonNull(sessions);
        this.active=Objects.requireNonNull(active);
        this.clock=Objects.requireNonNull(clock);
    }

    Authentication verify(String token) {
        if(token==null||token.isBlank()||token.length()>8192||token.chars().anyMatch(Character::isWhitespace))
            throw denied();
        var claims=tokens.verifyAccessToken(token);
        var now=clock.instant();
        if(claims==null||blank(claims.identityId())||blank(claims.sessionId())||blank(claims.subject())
                ||blank(claims.authMethod())||claims.linkedMethods()==null||claims.issuedAt()==null
                ||claims.expiresAt()==null||claims.issuedAt().isAfter(now)||!claims.expiresAt().isAfter(now)
                ||!claims.expiresAt().isAfter(claims.issuedAt()))throw denied();
        var session=sessions.findById(claims.sessionId()).orElseThrow(IdentityLoginReviewTokenVerifier::denied);
        if(!claims.sessionId().equals(session.id())||!claims.identityId().equals(session.identityId())
                ||!claims.subject().equals(session.subject())||!claims.authMethod().equals(session.authMethod())
                ||!claims.linkedMethods().equals(session.linkedMethods())
                ||session.expiresAt()==null||!session.isActive(clock.instant())
                ||!active.isActive(claims.identityId(),claims.sessionId())
                ||!claims.expiresAt().isAfter(clock.instant()))throw denied();
        var principal=new LoginAuthenticationPrincipal(claims.identityId(),claims.sessionId(),claims.subject(),
            claims.authMethod(),List.copyOf(claims.linkedMethods()));
        return new UsernamePasswordAuthenticationToken(principal,null,List.of());
    }

    private static boolean blank(String value){return value==null||value.isBlank();}
    private static AccessDeniedException denied(){return new AccessDeniedException("Review access proof unavailable");}
}
