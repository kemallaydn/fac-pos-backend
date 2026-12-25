package com.fac.pos.authorization.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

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
import com.fac.pos.terminal.repository.TerminalActivationRepository;
import com.fac.pos.terminal.repository.TrustedTerminalDeviceKeyRepository;
import com.fac.pos.terminal.entity.TerminalActivationRecord;
import com.fac.pos.terminal.entity.TrustedTerminalDeviceKey;
import java.time.Instant;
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
    private final TerminalActivationRepository activations = mock(TerminalActivationRepository.class);
    private final TrustedTerminalDeviceKeyRepository trustedKeys =
        mock(TrustedTerminalDeviceKeyRepository.class);
    private PosAuthorizationService auth;

    @BeforeEach
    void setup() {
        auth = new PosAuthorizationService(users, merchants, stores, terminals, memberships,
            assignments, activations, trustedKeys);
    }

    @Test
    void deniesUnknownIdentityWithoutCheckingTenant() {
        assertThrows(AccessDeniedException.class, () ->
            auth.requireStorePermission(IDENTITY_ID, merchantId, storeId, PosPermission.SELL));
    }

    @Test
    void deniesStoreOutsideMerchant() {
        mockIdentity();
        var merchant = mock(Merchant.class);
        when(merchant.getId()).thenReturn(merchantId);
        when(merchant.isActive()).thenReturn(true);
        when(merchants.findByIdAndStatus(merchantId, MerchantStatus.ACTIVE))
            .thenReturn(Optional.of(merchant));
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

        Terminal terminal = mock(Terminal.class);
        when(terminal.getId()).thenReturn(terminalId);
        when(terminal.getMerchantId()).thenReturn(merchantId);
        when(terminal.getStoreId()).thenReturn(storeId);
        when(terminal.getStatus()).thenReturn(TerminalStatus.ACTIVE);
        when(terminals.findByIdAndMerchantIdAndStoreIdAndStatus(
            terminalId, merchantId, storeId, TerminalStatus.ACTIVE))
            .thenReturn(Optional.of(terminal));
        // Database status ACTIVE alone is no longer trusted.
        assertThrows(AccessDeniedException.class, () ->
            auth.requireActiveTerminalForSale(IDENTITY_ID, merchantId, storeId, terminalId));

        Instant now = Instant.now();
        UUID keyId = UUID.randomUUID();
        TerminalActivationRecord record = mock(TerminalActivationRecord.class);
        when(record.getTrustedKeyId()).thenReturn(keyId);
        when(record.getMerchantId()).thenReturn(merchantId);
        when(record.getStoreId()).thenReturn(storeId);
        when(record.getTerminalId()).thenReturn(terminalId);
        when(record.getActivatedAt()).thenReturn(now.minusSeconds(10));
        when(record.getCredentialExpiresAt()).thenReturn(now.plusSeconds(1000));
        when(activations.findByMerchantIdAndStoreIdAndTerminalId(
            merchantId, storeId, terminalId)).thenReturn(Optional.of(record));
        // Activation record alone is insufficient without matching nonrevoked key.
        assertThrows(AccessDeniedException.class, () ->
            auth.requireActiveTerminalForSale(IDENTITY_ID, merchantId, storeId, terminalId));
        TrustedTerminalDeviceKey key = mock(TrustedTerminalDeviceKey.class);
        when(key.getId()).thenReturn(keyId);
        when(key.getMerchantId()).thenReturn(merchantId);
        when(key.getStoreId()).thenReturn(storeId);
        when(key.getTerminalId()).thenReturn(terminalId);
        when(key.getAttestedAt()).thenReturn(now.minusSeconds(60));
        when(key.getExpiresAt()).thenReturn(now.plusSeconds(1000));
        when(trustedKeys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
            merchantId, storeId, terminalId)).thenReturn(Optional.of(key));
        assertEquals(merchantId, auth.requireActiveTerminalForSale(
            IDENTITY_ID, merchantId, storeId, terminalId).merchantId());
        when(key.getRevokedAt()).thenReturn(now);
        assertThrows(AccessDeniedException.class, () ->
            auth.requireActiveTerminalForSale(IDENTITY_ID, merchantId, storeId, terminalId));
        when(key.getRevokedAt()).thenReturn(null);
        when(key.getStoreId()).thenReturn(UUID.randomUUID());
        assertThrows(AccessDeniedException.class, () ->
            auth.requireActiveTerminalForSale(IDENTITY_ID, merchantId, storeId, terminalId));
        when(key.getStoreId()).thenReturn(storeId);
        when(record.getTerminalId()).thenReturn(UUID.randomUUID());
        assertThrows(AccessDeniedException.class, () ->
            auth.requireActiveTerminalForSale(IDENTITY_ID, merchantId, storeId, terminalId));
        when(record.getTerminalId()).thenReturn(terminalId);
        when(key.getExpiresAt()).thenReturn(now.minusSeconds(1));
        assertThrows(AccessDeniedException.class, () ->
            auth.requireActiveTerminalForSale(IDENTITY_ID, merchantId, storeId, terminalId));
    }

    @Test
    void wrongIdentityOrInactiveUserCannotReachTenantReads() {
        var user = mock(PosUser.class);
        when(user.getId()).thenReturn(userId);
        when(user.getIdentityId()).thenReturn("different-identity");
        when(user.isActive()).thenReturn(true);
        when(users.findByIdentityIdAndActiveTrue(IDENTITY_ID)).thenReturn(Optional.of(user));
        assertThrows(AccessDeniedException.class, () ->
            auth.requireStorePermission(IDENTITY_ID, merchantId, storeId, PosPermission.SELL));
        when(user.getIdentityId()).thenReturn(IDENTITY_ID);
        when(user.isActive()).thenReturn(false);
        assertThrows(AccessDeniedException.class, () ->
            auth.requireStorePermission(IDENTITY_ID, merchantId, storeId, PosPermission.SELL));
        verifyNoInteractions(merchants, stores, memberships, assignments, terminals);
    }

    @Test
    void wrongReturnedScopeAndMembershipDenyEvenWithOwnerRole() {
        mockScope(MerchantRole.OWNER);
        var store = stores.findByIdAndMerchantIdAndStatus(storeId, merchantId, StoreStatus.ACTIVE)
            .orElseThrow();
        when(store.getId()).thenReturn(UUID.randomUUID());
        assertThrows(AccessDeniedException.class, () ->
            auth.requireStorePermission(IDENTITY_ID, merchantId, storeId, PosPermission.SELL));
        when(store.getId()).thenReturn(storeId);
        when(store.getMerchantId()).thenReturn(UUID.randomUUID());
        assertThrows(AccessDeniedException.class, () ->
            auth.requireStorePermission(IDENTITY_ID, merchantId, storeId, PosPermission.SELL));
        when(store.getMerchantId()).thenReturn(merchantId);
        var membership = memberships.findByMerchantIdAndUserIdAndActiveTrue(merchantId, userId)
            .orElseThrow();
        when(membership.getUserId()).thenReturn(UUID.randomUUID());
        assertThrows(AccessDeniedException.class, () ->
            auth.requireStorePermission(IDENTITY_ID, merchantId, storeId, PosPermission.SELL));
        when(membership.getUserId()).thenReturn(userId);
        when(membership.isActive()).thenReturn(false);
        assertThrows(AccessDeniedException.class, () ->
            auth.requireStorePermission(IDENTITY_ID, merchantId, storeId, PosPermission.SELL));
        when(membership.isActive()).thenReturn(true);
        assertEquals(storeId, auth.requireStorePermission(
            IDENTITY_ID, merchantId, storeId, PosPermission.SELL).storeId());
    }

    private void mockIdentity() {
        PosUser user = mock(PosUser.class);
        when(user.getId()).thenReturn(userId);
        when(user.getIdentityId()).thenReturn(IDENTITY_ID);
        when(user.isActive()).thenReturn(true);
        when(users.findByIdentityIdAndActiveTrue(IDENTITY_ID)).thenReturn(Optional.of(user));
    }

    private void mockScope(MerchantRole role) {
        mockIdentity();
        var merchant = mock(Merchant.class);
        when(merchant.getId()).thenReturn(merchantId);
        when(merchant.isActive()).thenReturn(true);
        when(merchants.findByIdAndStatus(merchantId, MerchantStatus.ACTIVE))
            .thenReturn(Optional.of(merchant));
        var store = mock(Store.class);
        when(store.getId()).thenReturn(storeId);
        when(store.getMerchantId()).thenReturn(merchantId);
        when(store.getStatus()).thenReturn(StoreStatus.ACTIVE);
        when(stores.findByIdAndMerchantIdAndStatus(storeId, merchantId, StoreStatus.ACTIVE))
            .thenReturn(Optional.of(store));
        MerchantMembership membership = mock(MerchantMembership.class);
        when(membership.getMerchantId()).thenReturn(merchantId);
        when(membership.getUserId()).thenReturn(userId);
        when(membership.isActive()).thenReturn(true);
        when(membership.getRole()).thenReturn(role);
        when(memberships.findByMerchantIdAndUserIdAndActiveTrue(merchantId, userId))
            .thenReturn(Optional.of(membership));
    }
}
