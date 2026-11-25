package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sales.entity.SaleIdempotencyKey;
import com.fac.pos.sales.entity.SaleReservationState;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class ReconciliationReviewAdmissionTest {
    private final UUID merchant=UUID.randomUUID(), store=UUID.randomUUID(), terminal=UUID.randomUUID(),
        transaction=UUID.randomUUID(), caseId=UUID.randomUUID(), saleId=UUID.randomUUID(),
        requesterId=UUID.randomUUID(), reviewerId=UUID.randomUUID();
    private final ReconciliationReviewAdmission.Scope scope=
        new ReconciliationReviewAdmission.Scope(merchant,store,terminal,transaction,caseId);
    private final PosAuthorizationService auth=mock(PosAuthorizationService.class);
    private final SaleReconciliationCaseRepository cases=mock(SaleReconciliationCaseRepository.class);
    private final SaleIdempotencyKeyRepository keys=mock(SaleIdempotencyKeyRepository.class);
    private final SaleReconciliationCase record=mock(SaleReconciliationCase.class);
    private final SaleIdempotencyKey sale=mock(SaleIdempotencyKey.class);
    private final ReconciliationReviewAdmission gate=new ReconciliationReviewAdmission(auth,cases,keys);
    private final AuthorizedStore requester=new AuthorizedStore(requesterId,merchant,store,MerchantRole.MANAGER);
    private final AuthorizedStore reviewer=new AuthorizedStore(reviewerId,merchant,store,MerchantRole.OWNER);

    private void grant(String identity,AuthorizedStore actor) {
        for(var permission:new PosPermission[]{PosPermission.REFUND,PosPermission.VIEW_REPORTS})
            when(auth.requireStorePermission(identity,merchant,store,permission)).thenReturn(actor);
    }

    @BeforeEach
    void fixture(){
        grant("requester",requester);grant("reviewer",reviewer);
        when(cases.findByMerchantIdAndStoreIdAndId(merchant,store,caseId)).thenReturn(Optional.of(record));
        when(record.getId()).thenReturn(caseId);
        when(record.getMerchantId()).thenReturn(merchant);
        when(record.getStoreId()).thenReturn(store);
        when(record.getTerminalId()).thenReturn(terminal);
        when(record.getSaleKeyId()).thenReturn(saleId);
        when(record.getStatus()).thenReturn(SaleReconciliationCase.Status.OPEN);
        when(record.getReason()).thenReturn(SaleReconciliationCase.Reason.PAYMENT_UNCERTAIN);
        when(keys.findById(saleId)).thenReturn(Optional.of(sale));
        when(sale.getId()).thenReturn(saleId);
        when(sale.getMerchantId()).thenReturn(merchant);
        when(sale.getStoreId()).thenReturn(store);
        when(sale.getTerminalId()).thenReturn(terminal);
        when(sale.getClientTransactionId()).thenReturn(transaction);
        when(sale.getState()).thenReturn(SaleReservationState.RESERVED);
    }

    @Test
    void returnsOnlyExactReadContextAndRechecksBothPermissions(){
        var result=gate.inspect("requester","reviewer",scope);
        assertEquals(scope,result.scope());
        assertEquals(saleId,result.saleReservationId());
        assertEquals(requesterId,result.requesterUserId());
        assertEquals(reviewerId,result.reviewerUserId());
        assertEquals(SaleReconciliationCase.Reason.PAYMENT_UNCERTAIN,result.reason());
        for(String actor:new String[]{"requester","reviewer"}) {
            verify(auth,times(2)).requireStorePermission(actor,merchant,store,PosPermission.REFUND);
            verify(auth,times(2)).requireStorePermission(actor,merchant,store,PosPermission.VIEW_REPORTS);
        }
        verify(cases).findByMerchantIdAndStoreIdAndId(merchant,store,caseId);
        verify(keys).findById(saleId);
        verifyNoMoreInteractions(cases,keys,auth);
    }

    @Test
    void identicalIdentityOrDifferentIdentityForSameUserDeniedBeforeLookup(){
        assertThrows(AccessDeniedException.class,()->gate.inspect("requester","requester",scope));
        grant("reviewer",new AuthorizedStore(requesterId,merchant,store,MerchantRole.OWNER));
        assertThrows(AccessDeniedException.class,()->gate.inspect("requester","reviewer",scope));
        verifyNoInteractions(cases,keys);
    }

    @Test
    void managerCannotReviewAndAuditorCannotRequest(){
        grant("reviewer",new AuthorizedStore(reviewerId,merchant,store,MerchantRole.MANAGER));
        assertThrows(AccessDeniedException.class,()->gate.inspect("requester","reviewer",scope));
        grant("reviewer",reviewer);
        grant("requester",new AuthorizedStore(requesterId,merchant,store,MerchantRole.AUDITOR));
        assertThrows(AccessDeniedException.class,()->gate.inspect("requester","reviewer",scope));
        verifyNoInteractions(cases,keys);
    }

    @Test
    void missingReportingPermissionDeniedBeforeLookup(){
        when(auth.requireStorePermission("reviewer",merchant,store,PosPermission.VIEW_REPORTS))
            .thenThrow(new AccessDeniedException("revoked"));
        assertThrows(AccessDeniedException.class,()->gate.inspect("requester","reviewer",scope));
        verifyNoInteractions(cases,keys);
    }

    @Test
    void foreignOrMissingCaseDeniedBeforeSaleLookup(){
        when(record.getTerminalId()).thenReturn(UUID.randomUUID());
        assertThrows(AccessDeniedException.class,()->gate.inspect("requester","reviewer",scope));
        when(cases.findByMerchantIdAndStoreIdAndId(merchant,store,caseId)).thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class,()->gate.inspect("requester","reviewer",scope));
        verifyNoInteractions(keys);
    }

    @Test
    void foreignSaleTransactionOrInvalidStateDenied(){
        when(sale.getClientTransactionId()).thenReturn(UUID.randomUUID());
        assertThrows(AccessDeniedException.class,()->gate.inspect("requester","reviewer",scope));
        when(sale.getClientTransactionId()).thenReturn(transaction);
        when(sale.getState()).thenReturn(null);
        assertThrows(AccessDeniedException.class,()->gate.inspect("requester","reviewer",scope));
    }

    @Test
    void reviewerRevokedAfterReadCannotReceiveContext(){
        when(auth.requireStorePermission("reviewer",merchant,store,PosPermission.REFUND))
            .thenReturn(reviewer).thenThrow(new AccessDeniedException("revoked"));
        assertThrows(AccessDeniedException.class,()->gate.inspect("requester","reviewer",scope));
        verify(keys).findById(saleId);
    }

    @Test
    void mismatchedAuthorizationScopeDenied(){
        grant("requester",new AuthorizedStore(requesterId,merchant,UUID.randomUUID(),MerchantRole.MANAGER));
        assertThrows(AccessDeniedException.class,()->gate.inspect("requester","reviewer",scope));
        verifyNoInteractions(cases,keys);
    }
}
