package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.aes.identitylogin.security.LoginAuthenticationPrincipal;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

class ReconciliationReviewDecisionCoordinatorTest {
    private final IdentityLoginReviewTokenVerifier tokens=mock(IdentityLoginReviewTokenVerifier.class);
    private final ReconciliationReviewSessionAdmission sessions=mock(ReconciliationReviewSessionAdmission.class);
    private final ReconciliationReviewDecisionJournal journal=mock(ReconciliationReviewDecisionJournal.class);
    private final ReconciliationReviewDecisionCoordinator coordinator=new ReconciliationReviewDecisionCoordinator(
        tokens,new CurrentPosIdentity(),sessions,journal);
    private final ReconciliationReviewAdmission.Scope scope=new ReconciliationReviewAdmission.Scope(
        UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID());
    private final UUID evidence=UUID.randomUUID(),request=UUID.randomUUID();
    private final ReconciliationReviewDecisionJournal.Decision decision=
        ReconciliationReviewDecisionJournal.Decision.APPROVE_HOLD;
    private final Authentication requester=verified("requester","session-1");
    private final Authentication reviewer=verified("reviewer","session-2");
    private final ReconciliationReviewAdmission.ReviewContext context=new ReconciliationReviewAdmission.ReviewContext(
        scope,UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),SaleReconciliationCase.Reason.TMS_UNCERTAIN);
    private final ReconciliationReviewDecisionJournal.Decided result=new ReconciliationReviewDecisionJournal.Decided(
        request,decision,Instant.parse("2026-11-26T08:00:00Z"),false);

    private static Authentication verified(String identity,String session) {
        return new UsernamePasswordAuthenticationToken(
            new LoginAuthenticationPrincipal(identity,session,"subject","PASSWORD",List.of()),null,List.of());
    }

    private void validProofs() {
        when(tokens.verify("requester-proof")).thenReturn(requester);
        when(tokens.verify("reviewer-proof")).thenReturn(reviewer);
        when(sessions.inspect(requester,reviewer,scope)).thenReturn(context);
        when(journal.decide(eq(scope),eq(evidence),eq(request),eq(decision),any())).thenAnswer(invocation->{
            ReconciliationReviewDecisionJournal.ReviewProof proof=invocation.getArgument(4);
            for(int i=0;i<3;i++)assertEquals(context,proof.revalidate());
            return result;
        });
    }

    private ReconciliationReviewDecisionJournal.Decided decide() {
        return coordinator.decide("requester-proof","reviewer-proof",scope,evidence,request,decision);
    }

    @Test
    void independentlyRevalidatesBothTokensAtEveryJournalCheckpoint() {
        validProofs();
        assertEquals(result,decide());
        verify(tokens,times(4)).verify("requester-proof");
        verify(tokens,times(4)).verify("reviewer-proof");
        verify(sessions,times(3)).inspect(requester,reviewer,scope);
        assertNull(requester.getCredentials());
        assertNull(reviewer.getCredentials());
    }

    @Test
    void sameIdentityOrSessionNeverEntersJournal() {
        when(tokens.verify("requester-proof")).thenReturn(requester);
        when(tokens.verify("reviewer-proof")).thenReturn(
            verified("requester","session-2"),verified("reviewer","session-1"));
        assertThrows(AccessDeniedException.class,this::decide);
        assertThrows(AccessDeniedException.class,this::decide);
        verifyNoInteractions(journal,sessions);
    }

    @Test
    void missingOrInvalidIndependentTokenNeverEntersJournal() {
        when(tokens.verify("requester-proof")).thenReturn(requester);
        when(tokens.verify("reviewer-proof")).thenThrow(new AccessDeniedException("invalid"));
        assertThrows(AccessDeniedException.class,this::decide);
        verifyNoInteractions(journal,sessions);
    }

    @Test
    void changedIdentityOrSessionCannotReuseTheInitialAdmission() {
        validProofs();
        when(tokens.verify("reviewer-proof")).thenReturn(reviewer,verified("reviewer","replacement-session"));
        assertThrows(AccessDeniedException.class,this::decide);
        verifyNoInteractions(sessions);
        when(tokens.verify("reviewer-proof")).thenReturn(reviewer,verified("replacement-identity","session-2"));
        assertThrows(AccessDeniedException.class,this::decide);
        verifyNoInteractions(sessions);
    }

    @Test
    void tokenRevocationDuringTransactionPropagatesWithoutAResult() {
        validProofs();
        when(tokens.verify("reviewer-proof")).thenReturn(reviewer,reviewer)
            .thenThrow(new AccessDeniedException("revoked"));
        assertThrows(AccessDeniedException.class,this::decide);
        verify(sessions).inspect(requester,reviewer,scope);
    }

    @Test
    void lostPermissionDuringTransactionPropagatesWithoutAResult() {
        validProofs();
        when(sessions.inspect(requester,reviewer,scope)).thenReturn(context)
            .thenThrow(new AccessDeniedException("permission revoked"));
        assertThrows(AccessDeniedException.class,this::decide);
        verify(sessions,times(2)).inspect(requester,reviewer,scope);
    }
}
