package com.fac.pos.authorization.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.authorization.repository.StoreAssignmentRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.entity.MerchantStatus;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.entity.StoreStatus;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.repository.TerminalRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class PosAuthorizationServiceTest {
    private static final String IDENTITY_ID = "identity-abc";
    private final UUID merchantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID terminalId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private final PosUserRepository users = mock(PosUserRepository.class);
    private final MerchantRepository merchants = mock(MerchantRepository.class);
    private final StoreRepository stores = mock(StoreRepository.class);
    private final TerminalRepository terminals = mock(TerminalRepository.class);
    private final MerchantMembershipRepository memberships = mock(MerchantMembershipRepository.class);
    private final StoreAssignmentRepository assignments = mock(StoreAssignmentRepository.class);
    private PosAuthorizationService auth;

    @BeforeEach
    void setup() {
        auth = new PosAuthorizationService(users, merchants, stores, terminals, memberships, assignments);
    }

    @Test
    void deniesUnknownIdentityWithoutCheckingTenant() {
        assertThrows(AccessDeniedException.class, () ->
            auth.requireStorePermission(IDENTITY_ID, merchantId, storeId, PosPermission.SELL));
    }

    @Test
    void deniesStoreOutsideMerchant() {
        mockIdentity();
        when(merchants.findByIdAndStatus(merchantId, MerchantStatus.ACTIVE))
            .thenReturn(Optional.of(mock(Merchant.class)));
        assertThrows(AccessDeniedException.class, () ->
            auth.requireStorePermission(IDENTITY_ID, merchantId, storeId, PosPermission.SELL));
    }

    @Test
    void cashierNeedsExplicitStoreAssignment() {
        mockScope(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            auth.requireStorePermission(IDENTITY_ID, merchantId, storeId, PosPermission.SELL));
    }

    @Test
    void cashierCanSellOnlyInAssignedStore() {
        mockScope(MerchantRole.CASHIER);
        when(assignments.existsByMerchantIdAndStoreIdAndUserIdAndActiveTrue(
            merchantId, storeId, userId)).thenReturn(true);
        var scope = auth.requireStorePermission(IDENTITY_ID, merchantId, storeId, PosPermission.SELL);
        assertEquals(storeId, scope.storeId());
        assertEquals(userId, scope.userId());
    }

    @Test
    void cashierCannotIssueRefundEvenWithStoreAssignment() {
        mockScope(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class, () ->
            auth.requireStorePermission(IDENTITY_ID, merchantId, storeId, PosPermission.REFUND));
    }

    @Test
    void saleRequiresActiveTerminalInSameTenantAndStore() {
        mockScope(MerchantRole.OWNER);
        assertThrows(AccessDeniedException.class, () ->
            auth.requireActiveTerminalForSale(IDENTITY_ID, merchantId, storeId, terminalId));

        when(terminals.findByIdAndMerchantIdAndStoreIdAndStatus(
            terminalId, merchantId, storeId, TerminalStatus.ACTIVE))
            .thenReturn(Optional.of(mock(Terminal.class)));
        assertEquals(merchantId, auth.requireActiveTerminalForSale(
            IDENTITY_ID, merchantId, storeId, terminalId).merchantId());
    }

    private void mockIdentity() {
        PosUser user = mock(PosUser.class);
        when(user.getId()).thenReturn(userId);
        when(users.findByIdentityIdAndActiveTrue(IDENTITY_ID)).thenReturn(Optional.of(user));
    }

    private void mockScope(MerchantRole role) {
        mockIdentity();
        when(merchants.findByIdAndStatus(merchantId, MerchantStatus.ACTIVE))
            .thenReturn(Optional.of(mock(Merchant.class)));
        when(stores.findByIdAndMerchantIdAndStatus(storeId, merchantId, StoreStatus.ACTIVE))
            .thenReturn(Optional.of(mock(Store.class)));
        MerchantMembership membership = mock(MerchantMembership.class);
        when(membership.getRole()).thenReturn(role);
        when(memberships.findByMerchantIdAndUserIdAndActiveTrue(merchantId, userId))
            .thenReturn(Optional.of(membership));
    }
}
