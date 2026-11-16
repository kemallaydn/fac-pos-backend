package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sales.entity.SaleIdempotencyKey;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import com.fac.pos.synchronization.repository.SaleProviderReferenceBindingRepository;
import com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class ProviderReferenceResolverTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID terminal = UUID.randomUUID();
    private final UUID caseId = UUID.randomUUID();
    private final UUID saleId = UUID.randomUUID();
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final SaleReconciliationCaseRepository cases = mock(SaleReconciliationCaseRepository.class);
    private final SaleIdempotencyKeyRepository sales = mock(SaleIdempotencyKeyRepository.class);
    private final SaleProviderReferenceBindingRepository bindings =
        mock(SaleProviderReferenceBindingRepository.class);
    private final ProviderReferenceVault vault = mock(ProviderReferenceVault.class);
    private final ProviderReferenceResolver resolver = new ProviderReferenceResolver(
        authorization, cases, sales, bindings, vault, true);

    @BeforeEach
    void setup() {
        when(vault.available()).thenReturn(true);
        var record = mock(SaleReconciliationCase.class);
        when(record.getMerchantId()).thenReturn(merchant);
        when(record.getStoreId()).thenReturn(store);
        when(record.getTerminalId()).thenReturn(terminal);
        when(record.getSaleKeyId()).thenReturn(saleId);
        when(record.getStatus()).thenReturn(SaleReconciliationCase.Status.OPEN);
        when(cases.findByMerchantIdAndStoreIdAndId(merchant, store, caseId))
            .thenReturn(Optional.of(record));

        var sale = mock(SaleIdempotencyKey.class);
        when(sale.getId()).thenReturn(saleId);
        when(sale.getMerchantId()).thenReturn(merchant);
        when(sale.getStoreId()).thenReturn(store);
        when(sale.getTerminalId()).thenReturn(terminal);
        when(sales.findById(saleId)).thenReturn(Optional.of(sale));

        var binding = mock(SaleProviderReferenceBinding.class);
        when(binding.getMerchantId()).thenReturn(merchant);
        when(binding.getStoreId()).thenReturn(store);
        when(binding.getTerminalId()).thenReturn(terminal);
        when(binding.getSaleKeyId()).thenReturn(saleId);
        when(binding.getProviderKind()).thenReturn(Kind.TMS);
        when(bindings.findByMerchantIdAndSaleKeyIdAndProviderKind(merchant, saleId, Kind.TMS))
            .thenReturn(Optional.of(binding));
        when(vault.resolveForTrustedInquiry(binding)).thenReturn("TMS-ISSUER-REFERENCE");
    }

    @Test
    void authorizedOpenCaseCanResolveOnlyExactKindAndScope() {
        var result = resolver.resolveForInternalInquiry(
            "operator", merchant, store, caseId, Kind.TMS);
        assertEquals(Optional.of("TMS-ISSUER-REFERENCE"), result);
        verify(authorization).requireStorePermission(
            "operator", merchant, store, PosPermission.VIEW_REPORTS);
        verify(vault).resolveForTrustedInquiry(any());
    }

    @Test
    void disabledGateRejectsBeforeReadingAnyCaseOrVault() {
        var disabled = new ProviderReferenceResolver(
            authorization, cases, sales, bindings, vault, false);
        clearInvocations(authorization, cases, sales, bindings, vault);
        assertThrows(AccessDeniedException.class, () -> disabled.resolveForInternalInquiry(
            "operator", merchant, store, caseId, Kind.TMS));
        verifyNoInteractions(authorization, cases, sales, bindings, vault);
    }

    @Test
    void deniedViewerCannotInspectCaseOrReference() {
        doThrow(new AccessDeniedException("forbidden")).when(authorization)
            .requireStorePermission("operator", merchant, store, PosPermission.VIEW_REPORTS);
        assertThrows(AccessDeniedException.class, () ->
            resolver.resolveForInternalInquiry("operator", merchant, store, caseId, Kind.TMS));
        verify(cases, never()).findByMerchantIdAndStoreIdAndId(any(), any(), any());
        verify(vault, never()).resolveForTrustedInquiry(any());
    }

    @Test
    void unrelatedSaleAndCrossTenantCaseFailClosed() {
        when(sales.findById(saleId)).thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class, () ->
            resolver.resolveForInternalInquiry("operator", merchant, store, caseId, Kind.TMS));
        verify(vault, never()).resolveForTrustedInquiry(any());
    }

    @Test
    void noVerifiedProviderBindingReturnsEmptyWithoutDecrypting() {
        when(bindings.findByMerchantIdAndSaleKeyIdAndProviderKind(merchant, saleId, Kind.ACQUIRER))
            .thenReturn(Optional.empty());
        var result = resolver.resolveForInternalInquiry(
            "operator", merchant, store, caseId, Kind.ACQUIRER);
        assertTrue(result.isEmpty());
        verify(vault, never()).resolveForTrustedInquiry(any());
    }

    @Test
    void vaultKeyUnavailabilityFailsBeforeCaseLookup() {
        when(vault.available()).thenReturn(false);
        assertThrows(AccessDeniedException.class, () ->
            resolver.resolveForInternalInquiry("operator", merchant, store, caseId, Kind.TMS));
        verify(cases, never()).findByMerchantIdAndStoreIdAndId(any(), any(), any());
    }
}
