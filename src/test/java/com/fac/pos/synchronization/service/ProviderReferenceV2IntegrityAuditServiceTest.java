package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import com.fac.pos.synchronization.port.ProviderReferenceAuditAuthority;
import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository;
import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository.V2AuditRow;
import com.fac.pos.synchronization.repository.SaleProviderReferenceBindingRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class ProviderReferenceV2IntegrityAuditServiceTest {
    private final ProviderReferenceAuditAuthority authority = mock(ProviderReferenceAuditAuthority.class);
    private final ProviderReferenceVaultRepository vault = mock(ProviderReferenceVaultRepository.class);
    private final SaleProviderReferenceBindingRepository bindings =
        mock(SaleProviderReferenceBindingRepository.class);
    private final ProviderReferenceCipherV2 cipher = mock(ProviderReferenceCipherV2.class);
    private final ProviderReferenceV2AuditTrail trail = mock(ProviderReferenceV2AuditTrail.class);
    private final UUID id = UUID.randomUUID();
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID terminal = UUID.randomUUID();
    private final UUID sale = UUID.randomUUID();
    private final ProviderReferenceCipher.Sealed sealed =
        new ProviderReferenceCipher.Sealed(new byte[12], new byte[32]);
    private final SaleProviderReferenceBinding binding = mock(SaleProviderReferenceBinding.class);

    private ProviderReferenceV2IntegrityAuditService audit(boolean enabled) {
        return new ProviderReferenceV2IntegrityAuditService(
            authority, vault, bindings, cipher, trail, enabled);
    }

    private V2AuditRow row() {
        return new V2AuditRow(id, merchant, store, terminal, sale, Kind.TMS, 2, sealed);
    }

    @BeforeEach
    void prepared() {
        when(cipher.available()).thenReturn(true);
        when(trail.available()).thenReturn(true);
        when(binding.getId()).thenReturn(id);
        when(binding.getMerchantId()).thenReturn(merchant);
        when(binding.getStoreId()).thenReturn(store);
        when(binding.getTerminalId()).thenReturn(terminal);
        when(binding.getSaleKeyId()).thenReturn(sale);
        when(binding.getProviderKind()).thenReturn(Kind.TMS);
        when(binding.getProviderIssuer()).thenReturn("VERIFIED_TMS");
        when(binding.getReferenceHmacSha256()).thenReturn("a".repeat(64));
    }

    @Test
    void disabledFeatureCannotReadGlobalTablesOrDecrypt() {
        clearInvocations(authority, vault, bindings, cipher, trail);
        assertThrows(AccessDeniedException.class,
            () -> audit(false).inspectPage("security-officer", null, 10));
        verifyNoInteractions(authority, vault, bindings, cipher, trail);
    }

    @Test
    void missingIdentityAndDeniedSecurityOfficerNeverReadGlobalData() {
        assertThrows(AccessDeniedException.class,
            () -> audit(true).inspectPage("", null, 10));
        doThrow(new AccessDeniedException("no officer authority"))
            .when(authority).requireSecurityAuditor("merchant-owner");
        assertThrows(AccessDeniedException.class,
            () -> audit(true).inspectPage("merchant-owner", null, 10));
        verifyNoInteractions(vault, bindings);
        verify(cipher, never()).open(any(), any());
    }

    @Test
    void invalidPageSizesDoNotTriggerGlobalScan() {
        assertThrows(IllegalArgumentException.class,
            () -> audit(true).inspectPage("security-officer", null, 0));
        assertThrows(IllegalArgumentException.class,
            () -> audit(true).inspectPage("security-officer", null, 101));
        verifyNoInteractions(vault, bindings);
    }

    @Test
    void missingV2KeyFailsBeforeGlobalRead() {
        when(cipher.available()).thenReturn(false);
        assertThrows(IllegalStateException.class,
            () -> audit(true).inspectPage("security-officer", null, 10));
        verifyNoInteractions(vault, bindings);
    }

    @Test
    void authenticatedPageDecryptsOnlyBoundedEntriesWithoutReturningReference() {
        when(vault.listVersionTwoAuditPage(null, 2)).thenReturn(List.of(
            row(), new V2AuditRow(UUID.randomUUID(), merchant, store, terminal,
                sale, Kind.TMS, 2, sealed)));
        when(bindings.findAllById(List.of(id))).thenReturn(List.of(binding));
        when(cipher.open(binding, sealed)).thenReturn("SENSITIVE-PROVIDER-REFERENCE");

        var page = audit(true).inspectPage("security-officer", null, 1);
        assertEquals(1, page.examined());
        assertEquals(id, page.nextAfterBindingId());
        assertTrue(page.hasMore());
        assertFalse(page.v1KeyRetirementAuthorized());
        assertFalse(page.toString().contains("SENSITIVE-PROVIDER-REFERENCE"));
        verify(authority).requireSecurityAuditor("security-officer");
        verify(cipher, times(1)).open(binding, sealed);
    }

    @Test
    void emptyPageReturnsNoNextCursorAndNoProviderReference() {
        when(vault.listVersionTwoAuditPage(id, 6)).thenReturn(List.of());
        var result = audit(true).inspectPage("security-officer", id, 5);
        assertEquals(0, result.examined());
        assertNull(result.nextAfterBindingId());
        assertFalse(result.hasMore());
        assertFalse(result.v1KeyRetirementAuthorized());
        verify(bindings).findAllById(List.of());
        verify(cipher, never()).open(any(), any());
    }

    @Test
    void brokenBindingOrCrossTenantEnvelopeFailsClosed() {
        when(vault.listVersionTwoAuditPage(null, 11)).thenReturn(List.of(row()));
        when(bindings.findAllById(List.of(id))).thenReturn(List.of());
        assertThrows(IllegalStateException.class,
            () -> audit(true).inspectPage("security-officer", null, 10));
        verify(cipher, never()).open(any(), any());

        clearInvocations(cipher);
        when(bindings.findAllById(List.of(id))).thenReturn(List.of(binding));
        when(binding.getMerchantId()).thenReturn(UUID.randomUUID());
        assertThrows(IllegalStateException.class,
            () -> audit(true).inspectPage("security-officer", null, 10));
        verify(cipher, never()).open(any(), any());
    }

    @Test
    void corruptedGcmTagAbortsWholePageWithoutSuccessResponse() {
        when(vault.listVersionTwoAuditPage(null, 11)).thenReturn(List.of(row()));
        when(bindings.findAllById(List.of(id))).thenReturn(List.of(binding));
        when(cipher.open(binding, sealed)).thenThrow(
            new IllegalStateException("authentication tag mismatch"));
        var error = assertThrows(IllegalStateException.class,
            () -> audit(true).inspectPage("security-officer", null, 10));
        assertEquals("Provider V2 integrity verification failed", error.getMessage());
        assertFalse(error.getMessage().contains("authentication tag"));
    }

    @Test
    void deniedGlobalAuditorProducesPseudonymousDeniedEventButNoGlobalRead() {
        doThrow(new AccessDeniedException("denied")).when(authority)
            .requireSecurityAuditor("untrusted-claim");
        assertThrows(AccessDeniedException.class,
            () -> audit(true).inspectPage("untrusted-claim", id, 7));
        verify(trail).record(any(UUID.class), eq("untrusted-claim"), eq(id),
            eq(ProviderReferenceV2AuditTrail.Outcome.DENIED), eq(7), eq(0));
        verifyNoInteractions(vault, bindings);
        verify(cipher, never()).open(any(), any());
    }

    @Test
    void completedAuditHasStartAndSuccessEventsWithSameServerScanId() {
        when(vault.listVersionTwoAuditPage(null, 2)).thenReturn(List.of(row()));
        when(bindings.findAllById(List.of(id))).thenReturn(List.of(binding));
        when(cipher.open(binding, sealed)).thenReturn("VERIFIED-REFERENCE");

        var result = audit(true).inspectPage("verified-auditor", null, 1);
        assertEquals(1, result.examined());

        var scanIds = org.mockito.ArgumentCaptor.forClass(UUID.class);
        var outcomes = org.mockito.ArgumentCaptor.forClass(
            ProviderReferenceV2AuditTrail.Outcome.class);
        verify(trail, times(2)).record(scanIds.capture(), eq("verified-auditor"),
            isNull(), outcomes.capture(), eq(1), anyInt());
        assertEquals(scanIds.getAllValues().get(0), scanIds.getAllValues().get(1));
        assertEquals(List.of(ProviderReferenceV2AuditTrail.Outcome.STARTED,
            ProviderReferenceV2AuditTrail.Outcome.SUCCEEDED), outcomes.getAllValues());
    }

    @Test
    void successAuditPersistenceFailureNeverInventsFailedScanResult() {
        when(vault.listVersionTwoAuditPage(null, 2)).thenReturn(List.of(row()));
        when(bindings.findAllById(List.of(id))).thenReturn(List.of(binding));
        when(cipher.open(binding, sealed)).thenReturn("VERIFIED-REFERENCE");
        doThrow(new IllegalStateException("audit database unavailable")).when(trail)
            .record(any(UUID.class), eq("verified-auditor"), isNull(),
                eq(ProviderReferenceV2AuditTrail.Outcome.SUCCEEDED), eq(1), eq(1));

        assertThrows(IllegalStateException.class,
            () -> audit(true).inspectPage("verified-auditor", null, 1));
        verify(trail).record(any(UUID.class), eq("verified-auditor"), isNull(),
            eq(ProviderReferenceV2AuditTrail.Outcome.STARTED), eq(1), eq(0));
        verify(trail, never()).record(any(UUID.class), eq("verified-auditor"), isNull(),
            eq(ProviderReferenceV2AuditTrail.Outcome.FAILED), anyInt(), anyInt());
    }

    @Test
    void corruptV2CiphertextRecordsFailureAfterStart() {
        when(vault.listVersionTwoAuditPage(null, 3)).thenReturn(List.of(row()));
        when(bindings.findAllById(List.of(id))).thenReturn(List.of(binding));
        when(cipher.open(binding, sealed)).thenThrow(new IllegalStateException("secret-vendor-trace"));
        var failure = assertThrows(IllegalStateException.class,
            () -> audit(true).inspectPage("verified-auditor", null, 2));
        assertFalse(failure.getMessage().contains("secret-vendor-trace"));
        verify(trail).record(any(UUID.class), eq("verified-auditor"), isNull(),
            eq(ProviderReferenceV2AuditTrail.Outcome.STARTED), eq(2), eq(0));
        verify(trail).record(any(UUID.class), eq("verified-auditor"), isNull(),
            eq(ProviderReferenceV2AuditTrail.Outcome.FAILED), eq(2), eq(0));
    }

    @Test
    void auditUnavailableBlocksBeforeAuthorizationOrGlobalRead() {
        when(trail.available()).thenReturn(false);
        assertThrows(IllegalStateException.class,
            () -> audit(true).inspectPage("verified-auditor", null, 10));
        verifyNoInteractions(authority, vault, bindings);
        verify(cipher, never()).open(any(), any());
    }

    @Test
    void missingVendorIssuerOrWrongKeyVersionCannotPass() {
        when(vault.listVersionTwoAuditPage(null, 11)).thenReturn(List.of(row()));
        when(bindings.findAllById(List.of(id))).thenReturn(List.of(binding));
        when(binding.getProviderIssuer()).thenReturn(null);
        assertThrows(IllegalStateException.class,
            () -> audit(true).inspectPage("security-officer", null, 10));

        var otherVersion = new V2AuditRow(id, merchant, store, terminal,
            sale, Kind.TMS, 7, sealed);
        when(vault.listVersionTwoAuditPage(null, 11)).thenReturn(List.of(otherVersion));
        when(binding.getProviderIssuer()).thenReturn("VERIFIED_TMS");
        assertThrows(IllegalStateException.class,
            () -> audit(true).inspectPage("security-officer", null, 10));
        verify(cipher, never()).open(any(), any());
    }
}
