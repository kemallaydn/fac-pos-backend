package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.aes.identitylogin.security.LoginAuthenticationPrincipal;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

class ReconciliationReviewSessionAdmissionTest {
    private final ReconciliationReviewAdmission admission=mock(ReconciliationReviewAdmission.class);
    private final ReconciliationReviewSessionAdmission.ActiveSessionVerifier active=mock(ReconciliationReviewSessionAdmission.ActiveSessionVerifier.class);
    private final ReconciliationReviewSessionAdmission boundary=new ReconciliationReviewSessionAdmission(
        new CurrentPosIdentity(),active,admission);
    private final ReconciliationReviewAdmission.Scope scope=new ReconciliationReviewAdmission.Scope(
        UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID());

    private Authentication verified(String identity,String session) {
        return new UsernamePasswordAuthenticationToken(
            new LoginAuthenticationPrincipal(identity,session,"user","PASSWORD",List.of()),null,List.of());
    }

    @Test
    void distinctSessionsRecheckedAfterStoreAdmission() {
        var context=new ReconciliationReviewAdmission.ReviewContext(scope,UUID.randomUUID(),
            UUID.randomUUID(),UUID.randomUUID(),com.fac.pos.synchronization.entity.SaleReconciliationCase.Reason.TMS_UNCERTAIN);
        when(active.isActive("requester","s1")).thenReturn(true);
        when(active.isActive("reviewer","s2")).thenReturn(true);
        when(admission.inspect("requester","reviewer",scope)).thenReturn(context);
        assertEquals(context,boundary.inspect(verified("requester","s1"),verified("reviewer","s2"),scope));
        var order=inOrder(active,admission);
        order.verify(active).isActive("requester","s1");
        order.verify(active).isActive("reviewer","s2");
        order.verify(admission).inspect("requester","reviewer",scope);
        order.verify(active).isActive("requester","s1");
        order.verify(active).isActive("reviewer","s2");
    }

    @Test
    void sameIdentityOrSessionDeniedBeforeLookup() {
        assertThrows(AccessDeniedException.class,()->boundary.inspect(verified("same","s1"),verified("same","s2"),scope));
        assertThrows(AccessDeniedException.class,()->boundary.inspect(verified("first","s1"),verified("second","s1"),scope));
        verifyNoInteractions(active,admission);
    }

    @Test
    void unverifiedAndBlankSessionDeniedBeforeLookup() {
        var fake=new UsernamePasswordAuthenticationToken("reviewer",null,List.of());
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            ()->boundary.inspect(verified("requester","s1"),fake,scope));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            ()->boundary.inspect(verified("requester","s1"),verified("reviewer",""),scope));
        verifyNoInteractions(active,admission);
    }

    @Test
    void inactiveSessionDeniedBeforeStoreAdmission() {
        when(active.isActive("requester","s1")).thenReturn(true);
        when(active.isActive("reviewer","s2")).thenReturn(false);
        assertThrows(AccessDeniedException.class,
            ()->boundary.inspect(verified("requester","s1"),verified("reviewer","s2"),scope));
        verifyNoInteractions(admission);
    }

    @Test
    void revocationDuringAdmissionDeniesResult() {
        when(active.isActive("requester","s1")).thenReturn(true,false);
        when(active.isActive("reviewer","s2")).thenReturn(true);
        when(admission.inspect("requester","reviewer",scope)).thenReturn(
            new ReconciliationReviewAdmission.ReviewContext(scope,UUID.randomUUID(),UUID.randomUUID(),
                UUID.randomUUID(),com.fac.pos.synchronization.entity.SaleReconciliationCase.Reason.TMS_UNCERTAIN));
        assertThrows(AccessDeniedException.class,
            ()->boundary.inspect(verified("requester","s1"),verified("reviewer","s2"),scope));
        verify(active,times(2)).isActive("requester","s1");
    }
}
