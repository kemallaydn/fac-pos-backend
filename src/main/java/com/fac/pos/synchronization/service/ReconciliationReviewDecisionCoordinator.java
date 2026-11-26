package com.fac.pos.synchronization.service;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

/**
 * Dormant internal composition for a continued-HOLD decision. Independently verifies
 * both bearer proofs again at every transaction boundary. No bean, HTTP route,
 * password reauthentication, provider call, credential storage or release authority.
 */
final class ReconciliationReviewDecisionCoordinator {
    private record Actor(String identityId,String sessionId) {}

    private final IdentityLoginReviewTokenVerifier tokens;
    private final CurrentPosIdentity identities;
    private final ReconciliationReviewSessionAdmission sessions;
    private final ReconciliationReviewDecisionJournal journal;

    ReconciliationReviewDecisionCoordinator(IdentityLoginReviewTokenVerifier tokens,CurrentPosIdentity identities,
            ReconciliationReviewSessionAdmission sessions,ReconciliationReviewDecisionJournal journal) {
        this.tokens=Objects.requireNonNull(tokens);
        this.identities=Objects.requireNonNull(identities);
        this.sessions=Objects.requireNonNull(sessions);
        this.journal=Objects.requireNonNull(journal);
    }

    ReconciliationReviewDecisionJournal.Decided decide(String requesterAccessToken,String reviewerAccessToken,
            ReconciliationReviewAdmission.Scope scope,UUID evidenceId,UUID requestId,
            ReconciliationReviewDecisionJournal.Decision decision) {
        var requester=actor(tokens.verify(requesterAccessToken));
        var reviewer=actor(tokens.verify(reviewerAccessToken));
        if(requester.identityId().equals(reviewer.identityId()) || requester.sessionId().equals(reviewer.sessionId()))
            throw denied();
        // Proofs are captured only for this synchronous call, never retained in fields or persisted.
        return journal.decide(scope,evidenceId,requestId,decision,()->{
            Authentication freshRequester=tokens.verify(requesterAccessToken);
            Authentication freshReviewer=tokens.verify(reviewerAccessToken);
            if(!requester.equals(actor(freshRequester)) || !reviewer.equals(actor(freshReviewer)))throw denied();
            return sessions.inspect(freshRequester,freshReviewer,scope);
        });
    }

    private Actor actor(Authentication authentication) {
        return new Actor(identities.requireIdentityId(authentication),identities.requireSessionId(authentication));
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Independent review proof changed");
    }
}
