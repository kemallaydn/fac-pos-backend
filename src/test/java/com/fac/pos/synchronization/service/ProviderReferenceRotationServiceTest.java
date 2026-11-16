package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import com.fac.pos.synchronization.repository.SaleProviderReferenceBindingRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class ProviderReferenceRotationServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID terminal = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final UUID bindingId = UUID.randomUUID();

    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final SaleProviderReferenceBindingRepository bindings =
        mock(SaleProviderReferenceBindingRepository.class);
    private final ProviderReferenceVault vault = mock(ProviderReferenceVault.class);
    private final PosAuditService audit = mock(PosAuditService.class);

    private ProviderReferenceRotationService enabled() {
        return new ProviderReferenceRotationService(authorization, bindings, vault, audit, true);
    }

    @BeforeEach
    void setup() {
        when(vault.available()).thenReturn(true);
        when(authorization.requireStorePermission("owner", merchant, store, PosPermission.MANAGE_TERMINALS))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, store, MerchantRole.OWNER));
        var record = mock(SaleProviderReferenceBinding.class);
        when(record.getMerchantId()).thenReturn(merchant);
        when(record.getStoreId()).thenReturn(store);
        when(record.getTerminalId()).thenReturn(terminal);
        when(record.getSaleKeyId()).thenReturn(UUID.randomUUID());
        when(bindings.findById(bindingId)).thenReturn(Optional.of(record));
    }

    @Test
    void firstOwnerRewrapWritesAuditInSameTransaction() {
        when(vault.rewrapVersionTwo(any(), eq(actor))).thenReturn(true);
        var result = enabled().rotateForOwner("owner", merchant, store, bindingId);
        assertEquals(bindingId, result.bindingId());
        assertEquals(2, result.keyVersion());
        assertFalse(result.duplicate());
        verify(vault).rewrapVersionTwo(any(), eq(actor));
        verify(audit).record(merchant, store, terminal, actor,
            "PROVIDER_REFERENCE_REWRAPPED_V2", bindingId, null);
    }

    @Test
    void duplicateRewrapDoesNotCreateSecondAudit() {
        when(vault.rewrapVersionTwo(any(), eq(actor))).thenReturn(false);
        var result = enabled().rotateForOwner("owner", merchant, store, bindingId);
        assertTrue(result.duplicate());
        verifyNoInteractions(audit);
    }

    @Test
    void disabledRotationRejectsBeforeAnyRead() {
        var disabled = new ProviderReferenceRotationService(
            authorization, bindings, vault, audit, false);
        clearInvocations(authorization, bindings, vault, audit);
        assertThrows(AccessDeniedException.class, () ->
            disabled.rotateForOwner("owner", merchant, store, bindingId));
        verifyNoInteractions(authorization, bindings, vault, audit);
    }

    @Test
    void managerCannotRotateDespiteManageTerminalsPermission() {
        when(authorization.requireStorePermission("manager", merchant, store, PosPermission.MANAGE_TERMINALS))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, store, MerchantRole.MANAGER));
        assertThrows(AccessDeniedException.class, () ->
            enabled().rotateForOwner("manager", merchant, store, bindingId));
        verify(bindings, never()).findById(any());
        verify(vault, never()).rewrapVersionTwo(any(), any());
    }

    @Test
    void deniedUserNeverLoadsBinding() {
        doThrow(new AccessDeniedException("forbidden"))
            .when(authorization).requireStorePermission("intruder", merchant, store,
                PosPermission.MANAGE_TERMINALS);
        assertThrows(AccessDeniedException.class, () ->
            enabled().rotateForOwner("intruder", merchant, store, bindingId));
        verify(bindings, never()).findById(any());
    }

    @Test
    void missingBindingIsNotDisclosed() {
        when(bindings.findById(bindingId)).thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class, () ->
            enabled().rotateForOwner("owner", merchant, store, bindingId));
        verify(vault, never()).rewrapVersionTwo(any(), any());
    }

    @Test
    void crossMerchantBindingIsRejected() {
        var other = mock(SaleProviderReferenceBinding.class);
        when(other.getMerchantId()).thenReturn(UUID.randomUUID());
        when(bindings.findById(bindingId)).thenReturn(Optional.of(other));
        assertThrows(AccessDeniedException.class, () ->
            enabled().rotateForOwner("owner", merchant, store, bindingId));
        verify(vault, never()).rewrapVersionTwo(any(), any());
    }

    @Test
    void vaultKeyMissingOrTamperingCannotProduceSuccessAudit() {
        when(vault.rewrapVersionTwo(any(), eq(actor)))
            .thenThrow(new IllegalStateException("V2 key missing"));
        assertThrows(IllegalStateException.class, () ->
            enabled().rotateForOwner("owner", merchant, store, bindingId));
        verifyNoInteractions(audit);
    }
}
