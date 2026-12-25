package com.fac.pos.authorization.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.aes.identitylogin.core.model.IdentityStatus;
import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.port.IdentityStore;
import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.entity.MerchantStatus;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class OwnerMembershipServiceTest {
    private final UUID merchantId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final UUID targetId = UUID.randomUUID();
    private final MerchantRepository merchants = mock(MerchantRepository.class);
    private final PosUserRepository users = mock(PosUserRepository.class);
    private final MerchantMembershipRepository memberships = mock(MerchantMembershipRepository.class);
    private final IdentityStore identities = mock(IdentityStore.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final OwnerMembershipService service = new OwnerMembershipService(
        merchants, users, memberships, identities, audit);

    private MerchantMembership allowOwner(MerchantRole actorRole) {
        when(identities.findById("owner-identity")).thenReturn(Optional.of(
            new LoginIdentity("owner-identity", IdentityStatus.ACTIVE,
                Instant.now(), Instant.now(), null, Map.of())));
        when(merchants.lockByIdAndStatus(merchantId, MerchantStatus.ACTIVE))
            .thenReturn(Optional.of(new Merchant(merchantId, "M", "Merchant", Instant.now())));
        PosUser actor = new PosUser(actorId, "owner-identity", "Owner", Instant.now());
        when(users.findByIdentityIdAndActiveTrue("owner-identity"))
            .thenReturn(Optional.of(actor));
        MerchantMembership membership = new MerchantMembership(
            UUID.randomUUID(), merchantId, actorId, actorRole, Instant.now());
        when(memberships.findByMerchantIdAndUserIdAndActiveTrue(merchantId, actorId))
            .thenReturn(Optional.of(membership));
        return membership;
    }

    @Test
    void preventsRemovalOfLastActiveOwner() {
        allowOwner(MerchantRole.OWNER);
        var target = new MerchantMembership(UUID.randomUUID(), merchantId, targetId,
            MerchantRole.OWNER, Instant.now());
        when(memberships.findByMerchantIdAndUserIdAndActiveTrue(merchantId, targetId))
            .thenReturn(Optional.of(target));
        when(memberships.countByMerchantIdAndRoleAndActiveTrue(merchantId, MerchantRole.OWNER))
            .thenReturn(1L);

        assertThrows(IllegalStateException.class,
            () -> service.deactivate("owner-identity", merchantId, targetId));
        assertThrows(IllegalStateException.class,
            () -> service.changeRole("owner-identity", merchantId, targetId, MerchantRole.MANAGER));
        assertTrue(target.isActive());
        verifyNoInteractions(audit);
    }

    @Test
    void allowsDemotionWhenAnotherOwnerExists() {
        allowOwner(MerchantRole.OWNER);
        var target = new MerchantMembership(UUID.randomUUID(), merchantId, targetId,
            MerchantRole.OWNER, Instant.now());
        when(memberships.findByMerchantIdAndUserIdAndActiveTrue(merchantId, targetId))
            .thenReturn(Optional.of(target));
        when(memberships.countByMerchantIdAndRoleAndActiveTrue(merchantId, MerchantRole.OWNER))
            .thenReturn(2L);
        service.changeRole("owner-identity", merchantId, targetId, MerchantRole.MANAGER);
        org.junit.jupiter.api.Assertions.assertEquals(MerchantRole.MANAGER, target.getRole());
        verify(audit).record(eq(merchantId), isNull(), isNull(), eq(actorId),
            eq("MEMBERSHIP_ROLE_CHANGED"), eq(targetId), isNull());
    }

    @Test
    void nonOwnerCannotManageMembership() {
        allowOwner(MerchantRole.CASHIER);
        assertThrows(AccessDeniedException.class,
            () -> service.deactivate("owner-identity", merchantId, targetId));
        verifyNoInteractions(audit);
    }

    @Test
    void grantRequiresActiveTargetAndActiveSharedIdentity() {
        allowOwner(MerchantRole.OWNER);
        PosUser target = mock(PosUser.class);
        when(target.isActive()).thenReturn(true);
        when(target.getId()).thenReturn(targetId);
        when(target.getIdentityId()).thenReturn("pending-identity");
        when(users.findById(targetId)).thenReturn(Optional.of(target));
        when(identities.findById("pending-identity")).thenReturn(Optional.of(
            new LoginIdentity("pending-identity", IdentityStatus.PENDING,
                Instant.now(), null, null, Map.of())));
        assertThrows(AccessDeniedException.class,
            () -> service.grant("owner-identity", merchantId, targetId, MerchantRole.OWNER));
        verify(memberships, never()).save(any());
        verifyNoInteractions(audit);
    }

    @Test
    void ownerAdmissionRejectsWrongTenantOrActorMembership() {
        allowOwner(MerchantRole.OWNER);
        when(memberships.findByMerchantIdAndUserIdAndActiveTrue(merchantId, actorId))
            .thenReturn(Optional.of(new MerchantMembership(UUID.randomUUID(),
                UUID.randomUUID(), actorId, MerchantRole.OWNER, Instant.now())));
        assertThrows(AccessDeniedException.class,
            () -> service.authorizeProvisioning("owner-identity", merchantId));
        verifyNoInteractions(audit);
    }

    @Test
    void wrongTargetMembershipCannotBeMutated() {
        allowOwner(MerchantRole.OWNER);
        var foreign = new MerchantMembership(UUID.randomUUID(), UUID.randomUUID(),
            targetId, MerchantRole.CASHIER, Instant.now());
        when(memberships.findByMerchantIdAndUserIdAndActiveTrue(merchantId, targetId))
            .thenReturn(Optional.of(foreign));
        assertThrows(AccessDeniedException.class,
            () -> service.deactivate("owner-identity", merchantId, targetId));
        assertThrows(AccessDeniedException.class,
            () -> service.changeRole("owner-identity", merchantId, targetId, MerchantRole.MANAGER));
        assertTrue(foreign.isActive());
        org.junit.jupiter.api.Assertions.assertEquals(MerchantRole.CASHIER, foreign.getRole());
        verifyNoInteractions(audit);
    }

    @Test
    void grantRejectsWrongTargetUserOrIdentity() {
        allowOwner(MerchantRole.OWNER);
        when(users.findById(targetId)).thenReturn(Optional.of(
            new PosUser(UUID.randomUUID(), "target", "Target", Instant.now())));
        assertThrows(AccessDeniedException.class,
            () -> service.grant("owner-identity", merchantId, targetId, MerchantRole.CASHIER));
        when(users.findById(targetId)).thenReturn(Optional.of(
            new PosUser(targetId, "target", "Target", Instant.now())));
        when(identities.findById("target")).thenReturn(Optional.of(new LoginIdentity(
            "foreign", IdentityStatus.ACTIVE, Instant.now(), Instant.now(), null, Map.of())));
        assertThrows(AccessDeniedException.class,
            () -> service.grant("owner-identity", merchantId, targetId, MerchantRole.CASHIER));
        verify(memberships, never()).save(any());
        verifyNoInteractions(audit);
    }
}
