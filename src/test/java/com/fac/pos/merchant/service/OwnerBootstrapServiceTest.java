package com.fac.pos.merchant.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.aes.identitylogin.core.model.IdentityStatus;
import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.port.IdentityStore;
import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OwnerBootstrapServiceTest {
    private final IdentityStore identities = mock(IdentityStore.class);
    private final MerchantRepository merchants = mock(MerchantRepository.class);
    private final StoreRepository stores = mock(StoreRepository.class);
    private final PosUserRepository users = mock(PosUserRepository.class);
    private final MerchantMembershipRepository memberships = mock(MerchantMembershipRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final OwnerBootstrapService bootstrap = new OwnerBootstrapService(
        identities, merchants, stores, users, memberships, audit);

    private OwnerBootstrapService.OwnerBootstrapCommand command() {
        return new OwnerBootstrapService.OwnerBootstrapCommand(
            "MERCHANT-1", "Store Group", "STORE-1", "Main Branch",
            "identity-owner", "Owner Name", "APPROVAL-REF-001");
    }

    @Test
    void createsOwnerAndStoreAtomicallyForActiveIdentity() {
        var now = Instant.now();
        when(identities.findById("identity-owner")).thenReturn(Optional.of(
            new LoginIdentity("identity-owner", IdentityStatus.ACTIVE, now, now, null, Map.of())));
        when(merchants.saveAndFlush(any(Merchant.class))).thenAnswer(i -> i.getArgument(0));
        when(stores.saveAndFlush(any(Store.class))).thenAnswer(i -> i.getArgument(0));
        when(users.saveAndFlush(any(PosUser.class))).thenAnswer(i -> i.getArgument(0));
        when(memberships.saveAndFlush(any(MerchantMembership.class))).thenAnswer(i -> i.getArgument(0));
        var result = bootstrap.provision(command());

        ArgumentCaptor<MerchantMembership> membership = ArgumentCaptor.forClass(MerchantMembership.class);
        verify(memberships).saveAndFlush(membership.capture());
        assertEquals(MerchantRole.OWNER, membership.getValue().getRole());
        assertEquals(result.merchantId(), membership.getValue().getMerchantId());
        assertEquals(result.ownerUserId(), membership.getValue().getUserId());
        verify(audit).record(eq(result.merchantId()), eq(result.storeId()),
            eq(null), eq(null), eq("OWNER_BOOTSTRAPPED"),
            eq(result.ownerUserId()), eq("APPROVAL-REF-001"));
    }

    @Test
    void deniesPendingIdentityWithoutWritingMerchant() {
        var now = Instant.now();
        when(identities.findById("identity-owner")).thenReturn(Optional.of(
            new LoginIdentity("identity-owner", IdentityStatus.PENDING, now, null, null, Map.of())));
        assertThrows(IllegalStateException.class, () -> bootstrap.provision(command()));
        verifyNoInteractions(merchants, stores, memberships, audit);
    }

    @Test
    void deniesDuplicateMerchantCode() {
        var now = Instant.now();
        when(identities.findById("identity-owner")).thenReturn(Optional.of(
            new LoginIdentity("identity-owner", IdentityStatus.ACTIVE, now, now, null, Map.of())));
        when(merchants.existsByCode("MERCHANT-1")).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> bootstrap.provision(command()));
        verify(merchants, never()).saveAndFlush(any());
        verifyNoInteractions(stores, memberships, audit);
    }

    @Test
    void rejectsMissingApprovalReference() {
        var original = command();
        var invalid = new OwnerBootstrapService.OwnerBootstrapCommand(
            original.merchantCode(), original.merchantName(), original.storeCode(),
            original.storeName(), original.identityId(), original.displayName(), " ");
        assertThrows(IllegalArgumentException.class, () -> bootstrap.provision(invalid));
        verifyNoInteractions(merchants, memberships, audit);
    }

    @Test
    void wrongActiveIdentityCannotCreateMerchant() {
        var now = Instant.now();
        when(identities.findById("identity-owner")).thenReturn(Optional.of(
            new LoginIdentity("other-identity", IdentityStatus.ACTIVE, now, now, null, Map.of())));
        assertThrows(IllegalStateException.class, () -> bootstrap.provision(command()));
        verifyNoInteractions(merchants, users, stores, memberships, audit);
    }

    @Test
    void inactiveOrWrongExistingPosUserRejectedBeforeMerchantWrite() {
        var now = Instant.now();
        when(identities.findById("identity-owner")).thenReturn(Optional.of(
            new LoginIdentity("identity-owner", IdentityStatus.ACTIVE, now, now, null, Map.of())));
        var wrong = new PosUser(java.util.UUID.randomUUID(), "wrong", "Real name", now);
        when(users.findByIdentityId("identity-owner")).thenReturn(Optional.of(wrong));
        assertThrows(IllegalStateException.class, () -> bootstrap.provision(command()));
        verify(merchants, never()).saveAndFlush(any());
        var inactive = mock(PosUser.class);
        when(users.findByIdentityId("identity-owner")).thenReturn(Optional.of(inactive));
        assertThrows(IllegalStateException.class, () -> bootstrap.provision(command()));
        verify(merchants, never()).saveAndFlush(any());
        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(stores, memberships, audit);
    }

    @Test
    void existingUserKeepsNameButMismatchedStoreReceiptStopsBeforeMembershipOrAudit() {
        var now = Instant.now();
        when(identities.findById("identity-owner")).thenReturn(Optional.of(
            new LoginIdentity("identity-owner", IdentityStatus.ACTIVE, now, now, null, Map.of())));
        var existing = new PosUser(java.util.UUID.randomUUID(), "identity-owner", "Existing name", now);
        when(users.findByIdentityId("identity-owner")).thenReturn(Optional.of(existing));
        when(merchants.saveAndFlush(any(Merchant.class))).thenAnswer(i -> i.getArgument(0));
        when(stores.saveAndFlush(any(Store.class))).thenReturn(new Store(
            java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), "STORE-1", "Main Branch", now));
        assertThrows(IllegalStateException.class, () -> bootstrap.provision(command()));
        assertEquals("Existing name", existing.getDisplayName());
        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(memberships, audit);
    }
}
