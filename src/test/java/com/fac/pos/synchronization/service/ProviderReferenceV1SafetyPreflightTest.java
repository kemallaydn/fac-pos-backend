package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository;
import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository.GlobalCutoverSnapshot;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class ProviderReferenceV1SafetyPreflightTest {
    private final ProviderReferenceVaultRepository repository =
        mock(ProviderReferenceVaultRepository.class);
    private final ProviderReferenceCipherV2 cipherV2 = new ProviderReferenceCipherV2(
        Base64.getEncoder().encodeToString(
            "fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8)));
    private final ProviderReferenceCipherV2 noKey = new ProviderReferenceCipherV2("");

    private ProviderReferenceV1SafetyPreflight guard(
            ProviderReferenceCipherV2 cipher, boolean enabled,
            boolean vaultEnabled, int writeVersion) {
        return new ProviderReferenceV1SafetyPreflight(
            repository, cipher, enabled, vaultEnabled, writeVersion);
    }

    @Test
    void disabledByDefaultNeverQueriesGlobalData() {
        guard(cipherV2, false, true, 1).verify();
        verifyNoInteractions(repository);
    }

    @Test
    void guardRequiresActualV2WriterAndVault() {
        assertThrows(IllegalStateException.class,
            () -> guard(cipherV2, true, false, 2).verify());
        assertThrows(IllegalStateException.class,
            () -> guard(cipherV2, true, true, 1).verify());
        assertThrows(IllegalStateException.class,
            () -> guard(noKey, true, true, 2).verify());
        verifyNoInteractions(repository);
    }

    @Test
    void refusesCutoverWhileDatabaseAllowsLegacyV1Inserts() {
        when(repository.globalCutoverSnapshot()).thenReturn(
            new GlobalCutoverSnapshot(true, 0, 8, 0));
        assertThrows(IllegalStateException.class,
            () -> guard(cipherV2, true, true, 2).verify());
    }

    @Test
    void refusesCutoverWithEvenOneUnrewrappedV1InAnotherStore() {
        when(repository.globalCutoverSnapshot()).thenReturn(
            new GlobalCutoverSnapshot(false, 1, 99, 0));
        assertThrows(IllegalStateException.class,
            () -> guard(cipherV2, true, true, 2).verify());
    }

    @Test
    void globalSnapshotPassingNeverDeletesKeysOrMutatesDatabase() {
        when(repository.globalCutoverSnapshot()).thenReturn(
            new GlobalCutoverSnapshot(false, 0, 12, 2));
        guard(cipherV2, true, true, 2).verify();
        verify(repository).globalCutoverSnapshot();
        verifyNoMoreInteractions(repository);
        // Missing escrow is a separate reconciliation concern, NOT a V1
        // decryption dependency. No implication of global key retirement.
    }

    @Test
    void globalInventoryFailurePreventsStartupInsteadOfFailingOpen() {
        when(repository.globalCutoverSnapshot()).thenThrow(
            new IllegalStateException("policy table missing"));
        assertThrows(IllegalStateException.class,
            () -> guard(cipherV2, true, true, 2).verify());
    }
}
