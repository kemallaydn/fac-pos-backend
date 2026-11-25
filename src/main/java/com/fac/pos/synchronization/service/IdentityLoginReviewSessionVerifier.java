package com.fac.pos.synchronization.service;

import com.aes.identitylogin.core.port.IdentityStore;
import com.aes.identitylogin.core.port.LoginSessionStore;
import java.time.Clock;
import java.util.Objects;

/** Read-only adapter for published identity-login 1.0.0. Not a bean or authentication endpoint.
 * Active session is not a substitute for verifying a fresh access token.
 */
final class IdentityLoginReviewSessionVerifier implements ReconciliationReviewSessionAdmission.ActiveSessionVerifier {
    private final IdentityStore identities;
    private final LoginSessionStore sessions;
    private final Clock clock;

    IdentityLoginReviewSessionVerifier(IdentityStore identities,LoginSessionStore sessions,Clock clock) {
        this.identities=Objects.requireNonNull(identities);
        this.sessions=Objects.requireNonNull(sessions);
        this.clock=Objects.requireNonNull(clock);
    }

    @Override
    public boolean isActive(String identityId,String sessionId) {
        if(identityId==null||identityId.isBlank()||sessionId==null||sessionId.isBlank())return false;
        var identity=identities.findById(identityId).orElse(null);
        if(identity==null||!identityId.equals(identity.id())||!identity.isActive()||identity.blockedAt()!=null)
            return false;
        var session=sessions.findById(sessionId).orElse(null);
        if(session==null||!sessionId.equals(session.id())||!identityId.equals(session.identityId())
                ||session.expiresAt()==null||session.createdAt()==null)return false;
        var now=clock.instant();
        return !session.createdAt().isAfter(now)&&session.isActive(now);
    }
}
