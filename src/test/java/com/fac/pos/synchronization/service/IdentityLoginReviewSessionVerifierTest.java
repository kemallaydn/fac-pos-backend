package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.aes.identitylogin.core.model.IdentityStatus;
import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.model.LoginSession;
import com.aes.identitylogin.core.model.SessionStatus;
import com.aes.identitylogin.core.port.IdentityStore;
import com.aes.identitylogin.core.port.LoginSessionStore;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class IdentityLoginReviewSessionVerifierTest {
    private final Instant now=Instant.parse("2026-11-25T12:00:00Z");
    private final IdentityStore identities=mock(IdentityStore.class);
    private final LoginSessionStore sessions=mock(LoginSessionStore.class);
    private final IdentityLoginReviewSessionVerifier verifier=new IdentityLoginReviewSessionVerifier(
        identities,sessions,Clock.fixed(now,ZoneOffset.UTC));

    private LoginIdentity identity(String id,Instant blocked){
        return new LoginIdentity(id,IdentityStatus.ACTIVE,now.minusSeconds(600),now.minusSeconds(600),blocked,Map.of());
    }
    private LoginSession session(String id,String actor,Instant created,Instant expires,Instant revoked){
        return new LoginSession(id,actor,"subject","PASSWORD",List.of(),"ANDROID",null,null,
            SessionStatus.ACTIVE,created,now,expires,revoked,Map.of());
    }
    private void activeIdentity(){
        when(identities.findById("actor")).thenReturn(Optional.of(identity("actor",null)));
    }

    @Test
    void validBindingIsReadOnlyAndRecheckedOnEachCall(){
        activeIdentity();
        when(sessions.findById("session")).thenReturn(
            Optional.of(session("session","actor",now.minusSeconds(30),now.plusSeconds(1),null)),
            Optional.of(session("session","actor",now.minusSeconds(30),now.plusSeconds(1),now)));
        assertTrue(verifier.isActive("actor","session"));
        assertFalse(verifier.isActive("actor","session"));
        verify(identities,times(2)).findById("actor");
        verify(sessions,times(2)).findById("session");
        verifyNoMoreInteractions(identities,sessions);
    }

    @Test
    void blankMissingForeignOrBlockedIdentityNeverChecksSession(){
        assertFalse(verifier.isActive("","session"));
        assertFalse(verifier.isActive("actor",null));
        when(identities.findById("actor")).thenReturn(Optional.empty(),
            Optional.of(identity("other",null)),Optional.of(identity("actor",now)));
        for(int i=0;i<3;i++)assertFalse(verifier.isActive("actor","session"));
        verifyNoInteractions(sessions);
    }

    @Test
    void rejectsExpiredRevokedForeignOrUnboundedSession(){
        activeIdentity();
        when(sessions.findById("session")).thenReturn(Optional.empty(),
            Optional.of(session("foreign","actor",now,now.plusSeconds(1),null)),
            Optional.of(session("session","other",now,now.plusSeconds(1),null)),
            Optional.of(session("session","actor",now,now,null)),
            Optional.of(session("session","actor",now,null,null)),
            Optional.of(session("session","actor",now.plusSeconds(1),now.plusSeconds(10),null)),
            Optional.of(session("session","actor",now,now.plusSeconds(1),now)));
        for(int i=0;i<7;i++)assertFalse(verifier.isActive("actor","session"));
    }

    @Test
    void backendStoreFailureDoesNotAuthorize(){
        activeIdentity();
        when(sessions.findById("session")).thenThrow(new IllegalStateException("unavailable"));
        assertThrows(IllegalStateException.class,()->verifier.isActive("actor","session"));
    }
}
