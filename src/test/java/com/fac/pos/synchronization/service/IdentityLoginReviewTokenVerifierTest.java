package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.aes.identitylogin.core.model.AccessTokenClaims;
import com.aes.identitylogin.core.model.LoginSession;
import com.aes.identitylogin.core.model.SessionStatus;
import com.aes.identitylogin.core.port.LoginSessionStore;
import com.aes.identitylogin.core.port.TokenService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class IdentityLoginReviewTokenVerifierTest {
    private final Instant now=Instant.parse("2026-11-25T12:00:00Z");
    private final TokenService tokens=mock(TokenService.class);
    private final LoginSessionStore sessions=mock(LoginSessionStore.class);
    private final ReconciliationReviewSessionAdmission.ActiveSessionVerifier active=
        mock(ReconciliationReviewSessionAdmission.ActiveSessionVerifier.class);
    private final IdentityLoginReviewTokenVerifier verifier=new IdentityLoginReviewTokenVerifier(
        tokens,sessions,active,Clock.fixed(now,ZoneOffset.UTC));

    private AccessTokenClaims claims(Instant issued,Instant expires){
        return new AccessTokenClaims("actor","session","subject","PASSWORD",List.of(),issued,expires);
    }
    private LoginSession session(String actor,String subject,Instant revoked){
        return new LoginSession("session",actor,subject,"PASSWORD",List.of(),"ANDROID",null,null,
            SessionStatus.ACTIVE,now.minusSeconds(60),now,now.plusSeconds(600),revoked,Map.of());
    }

    @Test
    void validTokenCreatesVerifiedPrincipalWithoutStoringToken(){
        when(tokens.verifyAccessToken("proof")).thenReturn(claims(now.minusSeconds(10),now.plusSeconds(10)));
        when(sessions.findById("session")).thenReturn(Optional.of(session("actor","subject",null)));
        when(active.isActive("actor","session")).thenReturn(true);
        var auth=verifier.verify("proof");
        assertTrue(auth.isAuthenticated());
        assertNull(auth.getCredentials());
        assertEquals("actor",new CurrentPosIdentity().requireIdentityId(auth));
        assertEquals("session",new CurrentPosIdentity().requireSessionId(auth));
        verify(tokens).verifyAccessToken("proof");
        verify(sessions).findById("session");
        verify(active).isActive("actor","session");
        verifyNoMoreInteractions(tokens,sessions,active);
    }

    @Test
    void malformedExpiredOrFutureTokenDeniedBeforeSessionLookup(){
        for(String value:new String[]{null,"","with space","x".repeat(8193)})
            assertThrows(AccessDeniedException.class,()->verifier.verify(value));
        verifyNoInteractions(tokens,sessions,active);
        when(tokens.verifyAccessToken("proof")).thenReturn(
            claims(now.minusSeconds(10),now),claims(now.plusSeconds(1),now.plusSeconds(10)));
        for(int i=0;i<2;i++)assertThrows(AccessDeniedException.class,()->verifier.verify("proof"));
        verifyNoInteractions(sessions,active);
    }

    @Test
    void foreignRevokedOrMissingSessionDenied(){
        when(tokens.verifyAccessToken("proof")).thenReturn(claims(now.minusSeconds(10),now.plusSeconds(10)));
        when(sessions.findById("session")).thenReturn(Optional.empty(),
            Optional.of(session("other","subject",null)),
            Optional.of(session("actor","other",null)),
            Optional.of(session("actor","subject",now)));
        for(int i=0;i<4;i++)assertThrows(AccessDeniedException.class,()->verifier.verify("proof"));
        verifyNoInteractions(active);
    }

    @Test
    void inactiveIdentityOrVerifierFailureNeverAuthorizes(){
        when(tokens.verifyAccessToken("proof")).thenReturn(claims(now.minusSeconds(10),now.plusSeconds(10)));
        when(sessions.findById("session")).thenReturn(Optional.of(session("actor","subject",null)));
        when(active.isActive("actor","session")).thenReturn(false).thenThrow(new IllegalStateException("unavailable"));
        assertThrows(AccessDeniedException.class,()->verifier.verify("proof"));
        assertThrows(IllegalStateException.class,()->verifier.verify("proof"));
    }
}
