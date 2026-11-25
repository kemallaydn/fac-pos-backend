package com.fac.pos.synchronization.service;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.Objects;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

/**
 * Proposed internal dual-session boundary. Both authentications must originate
 * from independent successful server-side authentication, never a client-supplied
 * identity or session assertion. An independent active-session verifier is mandatory.
 * No bean, endpoint, credential storage, decision or financial mutation.
 */
final class ReconciliationReviewSessionAdmission {
    @FunctionalInterface
    interface ActiveSessionVerifier {
        /** Must establish current identity/session binding, validity and revocation status. */
        boolean isActive(String identityId,String sessionId);
    }

    private record Actor(String identityId,String sessionId) {}
    private final CurrentPosIdentity identities;
    private final ActiveSessionVerifier active;
    private final ReconciliationReviewAdmission admission;

    ReconciliationReviewSessionAdmission(CurrentPosIdentity identities,ActiveSessionVerifier active,
            ReconciliationReviewAdmission admission) {
        this.identities=Objects.requireNonNull(identities);
        this.active=Objects.requireNonNull(active);
        this.admission=Objects.requireNonNull(admission);
    }

    ReconciliationReviewAdmission.ReviewContext inspect(Authentication requester,Authentication reviewer,
            ReconciliationReviewAdmission.Scope scope) {
        var first=actor(requester);
        var second=actor(reviewer);
        if(first.identityId().equals(second.identityId())||first.sessionId().equals(second.sessionId()))throw denied();
        requireActive(first,second);
        var context=admission.inspect(first.identityId(),second.identityId(),scope);
        if(context==null||!first.equals(actor(requester))||!second.equals(actor(reviewer)))throw denied();
        requireActive(first,second);
        return context;
    }

    private Actor actor(Authentication authentication) {
        return new Actor(identities.requireIdentityId(authentication),identities.requireSessionId(authentication));
    }

    private void requireActive(Actor first,Actor second) {
        if(!active.isActive(first.identityId(),first.sessionId())||
            !active.isActive(second.identityId(),second.sessionId()))throw denied();
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Independent reconciliation sessions required");
    }
}
