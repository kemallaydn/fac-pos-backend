package com.fac.pos.authorization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.aes.identitylogin.core.model.IdentityStatus;
import com.aes.identitylogin.core.model.LocalLoginMethod;
import com.aes.identitylogin.core.model.LocalMethodType;
import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.port.IdentityStore;
import com.aes.identitylogin.core.port.LocalMethodStore;
import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.authorization.repository.StoreAssignmentRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.entity.StoreStatus;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class OperatorProvisioningServiceTest {
    private final IdentityStore identities = mock(IdentityStore.class);
    private final LocalMethodStore methods = mock(LocalMethodStore.class);
    private final PosUserRepository users = mock(PosUserRepository.class);
    private final StoreRepository stores = mock(StoreRepository.class);
    private final MerchantMembershipRepository members = mock(MerchantMembershipRepository.class);
    private final StoreAssignmentRepository assignments = mock(StoreAssignmentRepository.class);
    private final OwnerMembershipService owners = mock(OwnerMembershipService.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final OperatorProvisioningService service = new OperatorProvisioningService(
        identities, methods, users, stores, members, assignments, owners, audit);
    private final UUID merchantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();

    private OperatorProvisioningService.ProvisionOperator command(MerchantRole role, List<UUID> storeIds) {
        return new OperatorProvisioningService.ProvisionOperator(
            "owner-id", merchantId, "target-id", "Kasiyer",
            role, storeIds, "OFFLINE-APPROVAL");
    }

    private void allowedTarget(boolean verified) {
        Instant now = Instant.now();
        when(owners.authorizeProvisioning("owner-id", merchantId)).thenReturn(actorId);
        when(identities.findById("target-id")).thenReturn(Optional.of(new LoginIdentity(
            "target-id", IdentityStatus.ACTIVE, now, now, null, Map.of())));
        when(methods.findByIdentityIdAndType("target-id", LocalMethodType.EMAIL))
            .thenReturn(Optional.of(new LocalLoginMethod(
                "method-id", "target-id", LocalMethodType.EMAIL,
                "person@example.test", "person@example.test",
                verified, "hashed-password", now, now, null, 0, null)));
        when(stores.findByIdAndMerchantIdAndStatus(storeId, merchantId, StoreStatus.ACTIVE))
            .thenReturn(Optional.of(new Store(storeId, merchantId,
                "STORE", "Mağaza", now)));
        when(users.findByIdentityId("target-id")).thenReturn(Optional.empty());
        when(users.saveAndFlush(any(PosUser.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void ownerCanProvisionVerifiedCashierOnlyAtApprovedStores() {
        allowedTarget(true);
        var result = service.provision(command(MerchantRole.CASHIER, List.of(storeId)));
        assertEquals(merchantId, result.merchantId());
        assertEquals(MerchantRole.CASHIER, result.role());
        assertEquals(List.of(storeId), result.storeIds());
        verify(owners).grant("owner-id", merchantId, result.userId(), MerchantRole.CASHIER);
        verify(members).flush();
        verify(assignments).save(any());
        verify(assignments).flush();
        verify(audit).record(eq(merchantId), eq(storeId), isNull(), eq(actorId),
            eq("STORE_ASSIGNED"), eq(result.userId()), isNull());
        verify(audit).record(eq(merchantId), isNull(), isNull(), eq(actorId),
            eq("OPERATOR_PROVISIONED"), eq(result.userId()), eq("OFFLINE-APPROVAL"));
    }

    @Test
    void cannotProvisionOwnerOrManagerOrSelf() {
        assertThrows(AccessDeniedException.class,
            () -> service.provision(command(MerchantRole.OWNER, List.of(storeId))));
        assertThrows(AccessDeniedException.class,
            () -> service.provision(command(MerchantRole.MANAGER, List.of(storeId))));
        var self = new OperatorProvisioningService.ProvisionOperator(
            "target-id", merchantId, "target-id", "Name", MerchantRole.CASHIER,
            List.of(storeId), "OFFLINE");
        assertThrows(AccessDeniedException.class, () -> service.provision(self));
        verifyNoInteractions(owners, assignments, audit);
    }

    @Test
    void nullStoreIdInMutableOrImmutableListFailsClosedWithoutRepositoryAccess() {
        // List.of(storeId).contains(null) throws NPE in Java 25, so the guard
        // must explicitly inspect each element without breaking the denial contract.
        for (List<UUID> invalidStores : List.of(
                java.util.Arrays.asList((UUID) null, storeId),
                java.util.Arrays.asList(storeId, null))) {
            assertThrows(AccessDeniedException.class,
                () -> service.provision(command(MerchantRole.CASHIER, invalidStores)));
        }
        verifyNoInteractions(identities, methods, users, stores, members, owners,
            assignments, audit);
    }

    @Test
    void cannotProvisionIdentityWithoutVerifiedEmailPassword() {
        allowedTarget(false);
        assertThrows(AccessDeniedException.class,
            () -> service.provision(command(MerchantRole.CASHIER, List.of(storeId))));
        verify(users, never()).saveAndFlush(any());
        verify(owners, never()).grant(any(), any(), any(), any());
        verifyNoInteractions(assignments, audit);
    }

    @Test
    void rejectsDuplicateOrCrossTenantOrInactiveStoreBeforeCreatingUser() {
        assertThrows(AccessDeniedException.class,
            () -> service.provision(command(MerchantRole.CASHIER, List.of(storeId, storeId))));
        allowedTarget(true);
        when(stores.findByIdAndMerchantIdAndStatus(storeId, merchantId, StoreStatus.ACTIVE))
            .thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class,
            () -> service.provision(command(MerchantRole.CASHIER, List.of(storeId))));
        verify(users, never()).saveAndFlush(any());
        verify(owners, never()).grant(any(), any(), any(), any());
        verifyNoInteractions(assignments, audit);
    }

    @Test
    void existingPosUserIsReusedWithoutMutatingGlobalDisplayName() {
        allowedTarget(true);
        PosUser existing = new PosUser(UUID.randomUUID(), "target-id", "Actual name", Instant.now());
        when(users.findByIdentityId("target-id")).thenReturn(Optional.of(existing));
        var result = service.provision(command(MerchantRole.AUDITOR, List.of(storeId)));
        assertEquals(existing.getId(), result.userId());
        assertEquals("Actual name", existing.getDisplayName());
        verify(users, never()).saveAndFlush(any());
        verify(owners).grant("owner-id", merchantId, existing.getId(), MerchantRole.AUDITOR);
    }

    @Test
    void inactiveExistingUserIsRejectedNoReactivation() {
        allowedTarget(true);
        PosUser inactive = mock(PosUser.class);
        when(users.findByIdentityId("target-id")).thenReturn(Optional.of(inactive));
        when(inactive.isActive()).thenReturn(false);
        assertThrows(AccessDeniedException.class,
            () -> service.provision(command(MerchantRole.CASHIER, List.of(storeId))));
        verify(owners, never()).grant(any(), any(), any(), any());
        verifyNoInteractions(assignments, audit);
    }

    @Test
    void nonOwnerCannotGrantMembershipOrStoreEvenIfTargetIsVerified() {
        allowedTarget(true);
        doThrow(new AccessDeniedException("POS access denied"))
            .when(owners).grant(eq("owner-id"), eq(merchantId), any(UUID.class),
                eq(MerchantRole.CASHIER));
        assertThrows(AccessDeniedException.class,
            () -> service.provision(command(MerchantRole.CASHIER, List.of(storeId))));
        verifyNoInteractions(assignments, audit);
    }

    @Test
    void unauthorizedCallerCannotProbeOrCreateTarget() {
        doThrow(new AccessDeniedException("POS access denied"))
            .when(owners).authorizeProvisioning("owner-id", merchantId);
        assertThrows(AccessDeniedException.class,
            () -> service.provision(command(MerchantRole.CASHIER, List.of(storeId))));
        verifyNoInteractions(identities, methods, stores, users, members, assignments, audit);
        verify(owners, never()).grant(any(), any(), any(), any());
    }

    @Test
    void wrongScopedVerifiedEmailAndStoreAndUserAreRejected() {
        allowedTarget(true);
        Instant now = Instant.now();
        when(methods.findByIdentityIdAndType("target-id", LocalMethodType.EMAIL))
            .thenReturn(Optional.of(new LocalLoginMethod("method", "foreign", LocalMethodType.EMAIL,
                "test@example.test", "test@example.test", true, "hash", now, now, null, 0, null)));
        assertThrows(AccessDeniedException.class,
            () -> service.provision(command(MerchantRole.CASHIER, List.of(storeId))));
        verifyNoInteractions(stores, users);
        allowedTarget(true);
        when(stores.findByIdAndMerchantIdAndStatus(storeId, merchantId, StoreStatus.ACTIVE))
            .thenReturn(Optional.of(new Store(storeId, UUID.randomUUID(), "STORE", "Foreign", now)));
        assertThrows(AccessDeniedException.class,
            () -> service.provision(command(MerchantRole.CASHIER, List.of(storeId))));
        verifyNoInteractions(users);
        allowedTarget(true);
        when(users.findByIdentityId("target-id")).thenReturn(Optional.of(
            new PosUser(UUID.randomUUID(), "foreign", "Foreign", now)));
        assertThrows(AccessDeniedException.class,
            () -> service.provision(command(MerchantRole.CASHIER, List.of(storeId))));
        verify(users, never()).saveAndFlush(any());
        verify(owners, never()).grant(any(), any(), any(), any());
        verifyNoInteractions(assignments, audit);
    }
}
