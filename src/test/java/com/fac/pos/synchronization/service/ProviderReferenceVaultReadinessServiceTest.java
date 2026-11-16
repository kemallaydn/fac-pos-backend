package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class ProviderReferenceVaultReadinessServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final ProviderReferenceVaultRepository repository =
        mock(ProviderReferenceVaultRepository.class);

    private ProviderReferenceVaultReadinessService enabled() {
        return new ProviderReferenceVaultReadinessService(authorization, repository, true);
    }

    @Test
    void ownerReceivesScopedCountsButNeverGlobalRetirementApproval() {
        when(authorization.requireStorePermission("owner", merchant, store, PosPermission.MANAGE_TERMINALS))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, store, MerchantRole.OWNER));
        when(repository.countVersionOneMissingV2(merchant, store)).thenReturn(3L);
        when(repository.countVersionTwo(merchant, store)).thenReturn(7L);
        when(repository.countVerifiedWithoutEscrow(merchant, store)).thenReturn(2L);

        var result = enabled().inspect("owner", merchant, store);
        assertEquals(merchant, result.merchantId());
        assertEquals(store, result.storeId());
        assertEquals(3, result.versionOneWithoutV2());
        assertEquals(7, result.versionTwoRecords());
        assertEquals(2, result.verifiedWithoutEscrow());
        assertFalse(result.globalV1RetirementAuthorized());
    }

    @Test
    void zeroOutstandingStillCannotDeclareGlobalRetirement() {
        when(authorization.requireStorePermission("owner", merchant, store, PosPermission.MANAGE_TERMINALS))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, store, MerchantRole.OWNER));
        assertFalse(enabled().inspect("owner", merchant, store).globalV1RetirementAuthorized());
    }

    @Test
    void managerDeniedEvenThoughRoleCanManageTerminals() {
        when(authorization.requireStorePermission("manager", merchant, store, PosPermission.MANAGE_TERMINALS))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, store, MerchantRole.MANAGER));
        assertThrows(AccessDeniedException.class, () -> enabled().inspect("manager", merchant, store));
        verifyNoInteractions(repository);
    }

    @Test
    void untrustedViewerDoesNotGetCrossStoreCounts() {
        doThrow(new AccessDeniedException("denied")).when(authorization)
            .requireStorePermission("intruder", merchant, store, PosPermission.MANAGE_TERMINALS);
        assertThrows(AccessDeniedException.class, () -> enabled().inspect("intruder", merchant, store));
        verifyNoInteractions(repository);
    }

    @Test
    void defaultDisabledDoesNotFetchAnyData() {
        var disabled = new ProviderReferenceVaultReadinessService(authorization, repository, false);
        assertThrows(AccessDeniedException.class, () -> disabled.inspect("owner", merchant, store));
        verifyNoInteractions(authorization, repository);
    }

    @Test
    void nullScopeRejectedBeforeQuery() {
        assertThrows(IllegalArgumentException.class, () -> enabled().inspect("owner", merchant, null));
        verifyNoInteractions(authorization, repository);
    }
}
