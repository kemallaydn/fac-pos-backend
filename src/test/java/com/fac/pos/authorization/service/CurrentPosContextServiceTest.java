package com.fac.pos.authorization.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.entity.MerchantStatus;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.entity.StoreStatus;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.dto.response.CurrentUserResponse;
import com.fac.pos.user.service.PosUserService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class CurrentPosContextServiceTest {
    private final UUID userId = UUID.randomUUID();
    private final UUID merchantId = UUID.randomUUID();
    private final PosUserService users = mock(PosUserService.class);
    private final MerchantMembershipRepository memberships = mock(MerchantMembershipRepository.class);
    private final MerchantRepository merchants = mock(MerchantRepository.class);
    private final StoreRepository stores = mock(StoreRepository.class);
    private final CurrentPosContextService service = new CurrentPosContextService(
        users, memberships, merchants, stores);

    private void activeUser() {
        when(users.requireActiveUser("verified-principal"))
            .thenReturn(new CurrentUserResponse(userId, "Test User"));
    }

    private MerchantMembership membership(MerchantRole role) {
        MerchantMembership membership = mock(MerchantMembership.class);
        when(membership.getMerchantId()).thenReturn(merchantId);
        when(membership.getRole()).thenReturn(role);
        return membership;
    }

    private void activeMerchant() {
        Merchant merchant = mock(Merchant.class);
        when(merchant.getName()).thenReturn("Authorized Merchant");
        when(merchants.findByIdAndStatus(merchantId, MerchantStatus.ACTIVE))
            .thenReturn(Optional.of(merchant));
    }

    private Store store(UUID storeId, String code, String name) {
        Store store = mock(Store.class);
        when(store.getId()).thenReturn(storeId);
        when(store.getCode()).thenReturn(code);
        when(store.getName()).thenReturn(name);
        return store;
    }

    @Test
    void requiresActivePosUserEvenIfIdentityPrincipalWasVerified() {
        when(users.requireActiveUser("verified-principal"))
            .thenThrow(new AccessDeniedException("POS access denied"));
        assertThrows(AccessDeniedException.class,
            () -> service.forVerifiedIdentity("verified-principal"));
        verify(memberships, never()).findAllByUserIdAndActiveTrue(userId);
    }

    @Test
    void noMembershipDisclosesNoTenantData() {
        activeUser();
        var result = service.forVerifiedIdentity("verified-principal");
        assertEquals(userId, result.userId());
        assertEquals(List.of(), result.merchants());
    }

    @Test
    void ownerSeesOnlyActiveStoresInsideActiveMemberMerchant() {
        activeUser();
        activeMerchant();
        MerchantMembership activeMembership = membership(MerchantRole.OWNER);
        when(memberships.findAllByUserIdAndActiveTrue(userId))
            .thenReturn(List.of(activeMembership));
        Store zeta = store(UUID.randomUUID(), "Z", "Zeta");
        Store alpha = store(UUID.randomUUID(), "A", "Alpha");
        when(stores.findAllByMerchantIdAndStatus(merchantId, StoreStatus.ACTIVE))
            .thenReturn(List.of(zeta, alpha));

        var result = service.forVerifiedIdentity("verified-principal");
        assertEquals(1, result.merchants().size());
        assertEquals(merchantId, result.merchants().getFirst().id());
        assertEquals(MerchantRole.OWNER, result.merchants().getFirst().role());
        assertEquals(List.of("Alpha", "Zeta"),
            result.merchants().getFirst().stores().stream().map(s -> s.name()).toList());
        verify(stores, never()).findActiveAssignedStores(merchantId, userId, StoreStatus.ACTIVE);
    }

    @Test
    void cashierUsesDatabaseEnforcedAssignedStoresOnly() {
        activeUser();
        activeMerchant();
        MerchantMembership activeMembership = membership(MerchantRole.CASHIER);
        when(memberships.findAllByUserIdAndActiveTrue(userId))
            .thenReturn(List.of(activeMembership));
        UUID assignedId = UUID.randomUUID();
        Store assignedStore = store(assignedId, "SHOP-1", "Assigned Store");
        when(stores.findActiveAssignedStores(merchantId, userId, StoreStatus.ACTIVE))
            .thenReturn(List.of(assignedStore));

        var result = service.forVerifiedIdentity("verified-principal");
        assertEquals(1, result.merchants().size());
        assertEquals(MerchantRole.CASHIER, result.merchants().getFirst().role());
        assertEquals(List.of(assignedId),
            result.merchants().getFirst().stores().stream().map(s -> s.id()).toList());
        verify(stores, never()).findAllByMerchantIdAndStatus(merchantId, StoreStatus.ACTIVE);
    }

    @Test
    void cashierWithoutActiveStoreAssignmentDoesNotDiscoverMerchant() {
        activeUser();
        activeMerchant();
        MerchantMembership activeMembership = membership(MerchantRole.CASHIER);
        when(memberships.findAllByUserIdAndActiveTrue(userId))
            .thenReturn(List.of(activeMembership));
        assertEquals(List.of(), service.forVerifiedIdentity("verified-principal").merchants());
    }

    @Test
    void auditorAlsoNeedsExplicitStoreAssignment() {
        activeUser();
        activeMerchant();
        MerchantMembership activeMembership = membership(MerchantRole.AUDITOR);
        when(memberships.findAllByUserIdAndActiveTrue(userId))
            .thenReturn(List.of(activeMembership));
        assertEquals(List.of(), service.forVerifiedIdentity("verified-principal").merchants());
        verify(stores, never()).findAllByMerchantIdAndStatus(merchantId, StoreStatus.ACTIVE);
    }

    @Test
    void inactiveMerchantHasNoDataEvenWithActiveMembership() {
        activeUser();
        MerchantMembership activeMembership = membership(MerchantRole.OWNER);
        when(memberships.findAllByUserIdAndActiveTrue(userId))
            .thenReturn(List.of(activeMembership));
        assertEquals(List.of(), service.forVerifiedIdentity("verified-principal").merchants());
        verify(stores, never()).findAllByMerchantIdAndStatus(merchantId, StoreStatus.ACTIVE);
    }
}
