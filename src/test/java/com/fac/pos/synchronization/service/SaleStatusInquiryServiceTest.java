package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sales.entity.SaleIdempotencyKey;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import com.fac.pos.synchronization.port.AcquirerStatusProbe;
import com.fac.pos.synchronization.port.ReconciliationProbeContext;
import com.fac.pos.synchronization.port.TmsStatusProbe;
import com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

class SaleStatusInquiryServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID terminal = UUID.randomUUID();
    private final UUID caseId = UUID.randomUUID();
    private final UUID saleId = UUID.randomUUID();
    private final UUID clientTransaction = UUID.randomUUID();

    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final SaleReconciliationCaseRepository cases = mock(SaleReconciliationCaseRepository.class);
    private final SaleIdempotencyKeyRepository keys = mock(SaleIdempotencyKeyRepository.class);
    private final AcquirerStatusProbe acquirer = mock(AcquirerStatusProbe.class);
    private final TmsStatusProbe tms = mock(TmsStatusProbe.class);
    private final SaleStatusInquiryService service = new SaleStatusInquiryService(
        authorization, cases, keys, acquirer, tms, true);

    @BeforeEach
    void validScope() {
        SaleReconciliationCase record = mock(SaleReconciliationCase.class);
        when(record.getId()).thenReturn(caseId);
        when(record.getMerchantId()).thenReturn(merchant);
        when(record.getStoreId()).thenReturn(store);
        when(record.getTerminalId()).thenReturn(terminal);
        when(record.getSaleKeyId()).thenReturn(saleId);

        SaleIdempotencyKey sale = mock(SaleIdempotencyKey.class);
        when(sale.getId()).thenReturn(saleId);
        when(sale.getMerchantId()).thenReturn(merchant);
        when(sale.getStoreId()).thenReturn(store);
        when(sale.getTerminalId()).thenReturn(terminal);
        when(sale.getClientTransactionId()).thenReturn(clientTransaction);

        when(cases.findByMerchantIdAndStoreIdAndId(merchant, store, caseId))
            .thenReturn(Optional.of(record));
        when(keys.findById(saleId)).thenReturn(Optional.of(sale));
    }

    @Test
    void defaultDisabledRejectsBeforeDatabaseOrProviderAccess() {
        var disabled = new SaleStatusInquiryService(
            authorization, cases, keys, acquirer, tms, false);
        clearInvocations(authorization, cases, keys, acquirer, tms);
        assertThrows(AccessDeniedException.class,
            () -> disabled.inquire("operator", merchant, store, caseId));
        verifyNoInteractions(authorization, cases, keys, acquirer, tms);
    }

    @Test
    void authorizedReadUsesServerResolvedTransactionScopeOnly() {
        when(acquirer.lookup(any())).thenReturn(AcquirerStatusProbe.Observation.CAPTURED);
        when(tms.lookup(any())).thenReturn(TmsStatusProbe.Observation.RECORDED);

        var result = service.inquire("operator", merchant, store, caseId);
        verify(authorization).requireStorePermission("operator", merchant, store, PosPermission.VIEW_REPORTS);
        ArgumentCaptor<ReconciliationProbeContext> scope =
            ArgumentCaptor.forClass(ReconciliationProbeContext.class);
        verify(acquirer, times(1)).lookup(scope.capture());
        verify(tms, times(1)).lookup(scope.getValue());
        assertEquals(merchant, scope.getValue().merchantId());
        assertEquals(store, scope.getValue().storeId());
        assertEquals(terminal, scope.getValue().terminalId());
        assertEquals(clientTransaction, scope.getValue().clientTransactionId());
        assertEquals(saleId, scope.getValue().saleReservationId());
        assertEquals(caseId, result.caseId());
        assertEquals(AcquirerStatusProbe.Observation.CAPTURED, result.acquiring());
        assertEquals(TmsStatusProbe.Observation.RECORDED, result.tms());
        assertTrue(result.manualReviewRequired());
    }

    @Test
    void missingProviderResponseNeverClaimsSuccess() {
        var result = service.inquire("operator", merchant, store, caseId);
        assertEquals(AcquirerStatusProbe.Observation.UNKNOWN, result.acquiring());
        assertEquals(TmsStatusProbe.Observation.UNKNOWN, result.tms());
        assertTrue(result.manualReviewRequired());
        verify(acquirer, times(1)).lookup(any());
        verify(tms, times(1)).lookup(any());
    }

    @Test
    void providerTimeoutDoesNotTriggerChargeOrRetryAndOtherProbeStillRuns() {
        when(acquirer.lookup(any())).thenThrow(new IllegalStateException("connection reset"));
        when(tms.lookup(any())).thenReturn(TmsStatusProbe.Observation.PENDING);
        var result = service.inquire("operator", merchant, store, caseId);
        assertEquals(AcquirerStatusProbe.Observation.UNKNOWN, result.acquiring());
        assertEquals(TmsStatusProbe.Observation.PENDING, result.tms());
        assertTrue(result.manualReviewRequired());
        verify(acquirer, times(1)).lookup(any());
        verify(tms, times(1)).lookup(any());
    }

    @Test
    void negativeProviderObservationsAlsoRequireManualReview() {
        when(acquirer.lookup(any())).thenReturn(AcquirerStatusProbe.Observation.DECLINED);
        when(tms.lookup(any())).thenReturn(TmsStatusProbe.Observation.REJECTED);
        var result = service.inquire("operator", merchant, store, caseId);
        assertTrue(result.manualReviewRequired());
        assertEquals(AcquirerStatusProbe.Observation.DECLINED, result.acquiring());
        assertEquals(TmsStatusProbe.Observation.REJECTED, result.tms());
    }

    @Test
    void noPermissionMeansNoCaseOrProviderLookup() {
        clearInvocations(cases, keys);
        doThrow(new AccessDeniedException("forbidden")).when(authorization)
            .requireStorePermission("operator", merchant, store, PosPermission.VIEW_REPORTS);
        assertThrows(AccessDeniedException.class,
            () -> service.inquire("operator", merchant, store, caseId));
        verifyNoInteractions(cases, keys, acquirer, tms);
    }

    @Test
    void invalidScopeAndNonexistentCaseFailBeforeProviderLookup() {
        assertThrows(IllegalArgumentException.class,
            () -> service.inquire("operator", merchant, store, null));
        when(cases.findByMerchantIdAndStoreIdAndId(merchant, store, caseId))
            .thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class,
            () -> service.inquire("operator", merchant, store, caseId));
        verifyNoInteractions(acquirer, tms);
    }

    @Test
    void missingOriginalSaleReservationNeverQueriesProviders() {
        when(keys.findById(saleId)).thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class,
            () -> service.inquire("operator", merchant, store, caseId));
        verifyNoInteractions(acquirer, tms);
    }

    @Test
    void conflictingTerminalBindingCannotBeUsedToProbeOtherMerchantSale() {
        var wrong = mock(SaleIdempotencyKey.class);
        when(wrong.getMerchantId()).thenReturn(merchant);
        when(wrong.getStoreId()).thenReturn(store);
        when(wrong.getTerminalId()).thenReturn(UUID.randomUUID());
        when(keys.findById(saleId)).thenReturn(Optional.of(wrong));
        assertThrows(AccessDeniedException.class,
            () -> service.inquire("operator", merchant, store, caseId));
        verifyNoInteractions(acquirer, tms);
    }

    @Test
    void bothProvidersReturningNullRemainUnknown() {
        when(acquirer.lookup(any())).thenReturn(null);
        when(tms.lookup(any())).thenReturn(null);
        var result = service.inquire("operator", merchant, store, caseId);
        assertEquals(AcquirerStatusProbe.Observation.UNKNOWN, result.acquiring());
        assertEquals(TmsStatusProbe.Observation.UNKNOWN, result.tms());
    }
}
