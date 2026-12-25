package com.fac.pos.authorization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.aes.identitylogin.core.model.IdentityStatus;
import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.port.IdentityStore;
import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.entity.StoreAssignment;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.authorization.repository.StoreAssignmentRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.entity.MerchantStatus;
import com.fac.pos.merchant.repository.MerchantRepository;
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
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

class OperatorRosterServiceTest {
    private static final String ACTOR = "verified-owner";
    private final UUID merchant = UUID.randomUUID();
    private final UUID ownerId = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private final UUID cashierId = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");
    private final UUID storeId = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-11-22T12:00:00Z");
    private final IdentityStore identities = mock(IdentityStore.class);
    private final PosUserRepository users = mock(PosUserRepository.class);
    private final MerchantRepository merchants = mock(MerchantRepository.class);
    private final MerchantMembershipRepository memberships = mock(MerchantMembershipRepository.class);
    private final StoreAssignmentRepository assignments = mock(StoreAssignmentRepository.class);
    private final StoreRepository stores = mock(StoreRepository.class);
    private final OperatorRosterService service = new OperatorRosterService(
        identities, users, merchants, memberships, assignments, stores);

    private MerchantMembership membership(UUID id, MerchantRole role) {
        return new MerchantMembership(UUID.randomUUID(), merchant, id, role, now);
    }

    private void ownerAccess() {
        when(identities.findById(ACTOR)).thenReturn(Optional.of(new LoginIdentity(
            ACTOR, IdentityStatus.ACTIVE, now, now, null, Map.of())));
        when(users.findByIdentityIdAndActiveTrue(ACTOR)).thenReturn(Optional.of(
            new PosUser(ownerId, ACTOR, "Owner", now)));
        when(merchants.findByIdAndStatus(merchant, MerchantStatus.ACTIVE))
            .thenReturn(Optional.of(new Merchant(merchant,"MERCHANT","Merchant",now)));
        when(memberships.findByMerchantIdAndUserIdAndActiveTrue(merchant, ownerId))
            .thenReturn(Optional.of(membership(ownerId, MerchantRole.OWNER)));
    }

    @Test
    void ownerReceivesOnlyScopedActiveAssignmentsAndNoIdentitySecrets() {
        ownerAccess();
        var owner = membership(ownerId, MerchantRole.OWNER);
        var cashier = membership(cashierId, MerchantRole.CASHIER);
        when(memberships.findByMerchantIdAndActiveTrueOrderByUserIdAsc(
            eq(merchant), any(Pageable.class))).thenReturn(List.of(owner, cashier));
        when(users.findAllById(any())).thenReturn(List.of(
            new PosUser(ownerId, ACTOR, "Owner", now),
            new PosUser(cashierId, "active-cashier", "Cashier", now)));
        when(stores.findAllByMerchantIdAndIdInAndStatus(
                eq(merchant), any(), eq(StoreStatus.ACTIVE)))
            .thenReturn(List.of(new Store(storeId, merchant, "ST1", "Store", now)));
        when(assignments.findAllByMerchantIdAndUserIdInAndActiveTrue(eq(merchant), any()))
            .thenReturn(List.of(
                new StoreAssignment(UUID.randomUUID(), merchant, storeId, cashierId, now),
                new StoreAssignment(UUID.randomUUID(), merchant, UUID.randomUUID(), cashierId, now)));
        var roster = service.list(ACTOR, merchant, null, 20);
        assertEquals(2, roster.operators().size());
        assertEquals(merchant, roster.merchantId());
        assertNull(roster.nextAfterUserId());
        assertEquals("Owner", roster.operators().getFirst().displayName());
        assertTrue(roster.operators().getFirst().allActiveStores());
        assertEquals(List.of(), roster.operators().getFirst().assignedStoreIds());
        assertEquals(List.of(storeId), roster.operators().getLast().assignedStoreIds());
        verify(stores).findAllByMerchantIdAndIdInAndStatus(
            eq(merchant),
            argThat(ids -> ids.size() == 2 && ids.contains(storeId)),
            eq(StoreStatus.ACTIVE));
        verify(stores, never()).findAllByMerchantIdAndStatus(any(UUID.class), any());
        assertFalse(roster.operators().getLast().allActiveStores());
        assertTrue(roster.operators().getLast().posUserActive());
    }

    @Test
    void nonOwnerAndInvalidIdentityNeverEnumerateStaff() {
        assertThrows(AccessDeniedException.class, () -> service.list("unknown", merchant, null, 20));
        verifyNoInteractions(memberships, assignments, stores);

        ownerAccess();
        when(memberships.findByMerchantIdAndUserIdAndActiveTrue(merchant, ownerId))
            .thenReturn(Optional.of(membership(ownerId, MerchantRole.MANAGER)));
        assertThrows(AccessDeniedException.class, () -> service.list(ACTOR, merchant, null, 20));
        verify(memberships, never()).findByMerchantIdAndActiveTrueOrderByUserIdAsc(
            any(UUID.class), any(Pageable.class));
        verifyNoInteractions(assignments, stores);
    }

    @Test
    void malformedMembershipPageCannotEnumerateDependentData() {
        ownerAccess();
        var owner = membership(ownerId, MerchantRole.OWNER);
        var cashier = membership(cashierId, MerchantRole.CASHIER);
        var foreign = new MerchantMembership(UUID.randomUUID(), UUID.randomUUID(), cashierId, MerchantRole.CASHIER, now);
        for (var malformed : List.of(List.of(owner,owner),List.of(cashier,owner),List.of(foreign),List.of(owner,cashier,foreign))) {
            when(memberships.findByMerchantIdAndActiveTrueOrderByUserIdAsc(eq(merchant),any(Pageable.class))).thenReturn(malformed);
            assertThrows(IllegalStateException.class, () -> service.list(ACTOR,merchant,null,1));
        }
        when(memberships.findByMerchantIdAndActiveTrueAndUserIdGreaterThanOrderByUserIdAsc(eq(merchant),eq(ownerId),any(Pageable.class)))
            .thenReturn(List.of(owner));
        assertThrows(IllegalStateException.class, () -> service.list(ACTOR,merchant,ownerId,1));
        verify(users, never()).findAllById(any());
        verifyNoInteractions(assignments,stores);
    }

    @Test
    void dependentBatchesCannotIntroduceForeignUsersOrAssignmentsOrActiveStores() {
        ownerAccess();
        var cashier = membership(cashierId, MerchantRole.CASHIER);
        when(memberships.findByMerchantIdAndActiveTrueOrderByUserIdAsc(eq(merchant),any(Pageable.class))).thenReturn(List.of(cashier));
        var valid = new PosUser(cashierId,"cashier","Cashier",now);
        var foreignUser = new PosUser(UUID.randomUUID(),"foreign","Foreign",now);
        when(users.findAllById(any())).thenReturn(List.of(valid,foreignUser));
        assertThrows(IllegalStateException.class, () -> service.list(ACTOR,merchant,null,20));
        when(users.findAllById(any())).thenReturn(List.of(valid));
        var foreign = new StoreAssignment(UUID.randomUUID(),UUID.randomUUID(),storeId,cashierId,now);
        var correct = new StoreAssignment(UUID.randomUUID(),merchant,storeId,cashierId,now);
        when(assignments.findAllByMerchantIdAndUserIdInAndActiveTrue(eq(merchant),any())).thenReturn(List.of(foreign),List.of(correct,correct),List.of(correct));
        assertThrows(IllegalStateException.class, () -> service.list(ACTOR,merchant,null,20));
        assertThrows(IllegalStateException.class, () -> service.list(ACTOR,merchant,null,20));
        when(stores.findAllByMerchantIdAndIdInAndStatus(eq(merchant),any(),eq(StoreStatus.ACTIVE))).thenReturn(
            List.of(new Store(storeId,UUID.randomUUID(),"ST1","Foreign",now)));
        assertThrows(IllegalStateException.class, () -> service.list(ACTOR,merchant,null,20));
    }

    @Test
    void cursorAndLimitNeverExceedFixedBoundAndAreExclusive() {
        ownerAccess();
        var owner = membership(ownerId, MerchantRole.OWNER);
        var cashier = membership(cashierId, MerchantRole.CASHIER);
        when(memberships.findByMerchantIdAndActiveTrueOrderByUserIdAsc(
            eq(merchant), any(Pageable.class))).thenReturn(List.of(owner, cashier));
        when(users.findAllById(any())).thenReturn(List.of(new PosUser(ownerId, ACTOR, "Owner", now)));
        // Empty page assignments must not issue an unbounded store lookup.
        when(assignments.findAllByMerchantIdAndUserIdInAndActiveTrue(
            eq(merchant), any())).thenReturn(List.of());
        var first = service.list(ACTOR, merchant, null, 1);
        assertEquals(1, first.operators().size());
        assertEquals(ownerId, first.nextAfterUserId());
        verify(memberships).findByMerchantIdAndActiveTrueOrderByUserIdAsc(
            eq(merchant), argThat(p -> p.getPageSize() == 2));

        when(memberships.findByMerchantIdAndActiveTrueAndUserIdGreaterThanOrderByUserIdAsc(
            eq(merchant), eq(ownerId), any(Pageable.class)))
            .thenReturn(List.of(cashier));
        when(users.findAllById(any())).thenReturn(List.of(
            new PosUser(cashierId, "cashier", "Cashier", now)));
        var next = service.list(ACTOR, merchant, ownerId, 1);
        assertEquals(cashierId, next.operators().getFirst().userId());
        verifyNoMoreInteractions(stores);
        assertNull(next.nextAfterUserId());
        verify(memberships).findByMerchantIdAndActiveTrueAndUserIdGreaterThanOrderByUserIdAsc(
            eq(merchant), eq(ownerId), argThat(p -> p.getPageSize() == 2));

        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> service.list(ACTOR, merchant, null, 51)).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> service.list(ACTOR, merchant, null, 0)).getStatusCode().value());
    }
}
