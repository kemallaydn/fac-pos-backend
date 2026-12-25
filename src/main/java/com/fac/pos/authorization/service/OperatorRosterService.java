package com.fac.pos.authorization.service;

import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.port.IdentityStore;
import com.fac.pos.authorization.dto.response.OperatorRosterResponse;
import com.fac.pos.authorization.dto.response.OperatorRosterResponse.OperatorRosterEntry;
import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.entity.StoreAssignment;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.authorization.repository.StoreAssignmentRepository;
import com.fac.pos.merchant.entity.MerchantStatus;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.StoreStatus;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.util.List;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * OWNER-only merchant member read; all authority from the verified server JWT.
 * This does not grant a role, register an identity or activate a terminal.
 */
@Service
public class OperatorRosterService {
    private static final int MAX_LIMIT = 50;

    private final IdentityStore identities;
    private final PosUserRepository users;
    private final MerchantRepository merchants;
    private final MerchantMembershipRepository memberships;
    private final StoreAssignmentRepository assignments;
    private final StoreRepository stores;

    public OperatorRosterService(
            IdentityStore identities, PosUserRepository users, MerchantRepository merchants,
            MerchantMembershipRepository memberships, StoreAssignmentRepository assignments,
            StoreRepository stores) {
        this.identities = identities;
        this.users = users;
        this.merchants = merchants;
        this.memberships = memberships;
        this.assignments = assignments;
        this.stores = stores;
    }

    @Transactional(readOnly = true)
    public OperatorRosterResponse list(String verifiedActor, UUID merchantId,
            UUID afterUserId, int limit) {
        if (merchantId == null || limit < 1 || limit > MAX_LIMIT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid roster request");
        }
        // No one can list staff merely by supplying a merchant UUID. The
        // controller never accepts an actor from headers or JSON.
        if (verifiedActor == null || verifiedActor.isBlank()) throw denied();
        identities.findById(verifiedActor).filter(LoginIdentity::isActive)
            .filter(identity -> verifiedActor.equals(identity.id()))
            .orElseThrow(OperatorRosterService::denied);
        PosUser actor = users.findByIdentityIdAndActiveTrue(verifiedActor)
            .orElseThrow(OperatorRosterService::denied);
        if (actor.getId() == null || !actor.isActive() || !verifiedActor.equals(actor.getIdentityId())) throw denied();
        var merchant = merchants.findByIdAndStatus(merchantId, MerchantStatus.ACTIVE)
            .orElseThrow(OperatorRosterService::denied);
        if (!merchantId.equals(merchant.getId()) || !merchant.isActive()) throw denied();
        MerchantMembership member = memberships.findByMerchantIdAndUserIdAndActiveTrue(
            merchantId, actor.getId()).orElseThrow(OperatorRosterService::denied);
        if (!member.isActive() || !merchantId.equals(member.getMerchantId())
                || !actor.getId().equals(member.getUserId()) || member.getRole() != MerchantRole.OWNER) throw denied();

        var page = PageRequest.of(0, limit + 1);
        List<MerchantMembership> fetched = afterUserId == null
            ? memberships.findByMerchantIdAndActiveTrueOrderByUserIdAsc(merchantId, page)
            : memberships.findByMerchantIdAndActiveTrueAndUserIdGreaterThanOrderByUserIdAsc(
                merchantId, afterUserId, page);
        validateMemberships(fetched, merchantId, afterUserId, limit + 1);
        List<MerchantMembership> selected = fetched.stream().limit(limit).toList();
        boolean more = fetched.size() > limit;
        UUID next = more ? selected.getLast().getUserId() : null;
        if (selected.isEmpty()) return new OperatorRosterResponse(merchantId, List.of(), null);

        List<UUID> userIds = selected.stream().map(MerchantMembership::getUserId).toList();
        Set<UUID> selectedIds = Set.copyOf(userIds);
        Map<UUID, PosUser> pageUsers = new HashMap<>();
        for (var user : users.findAllById(userIds)) {
            if (user == null || user.getId() == null || !selectedIds.contains(user.getId())
                    || user.getDisplayName() == null || user.getDisplayName().isBlank()
                    || user.getDisplayName().length() > 160 || pageUsers.putIfAbsent(user.getId(), user) != null) {
                throw inconsistent();
            }
        }
        if (!pageUsers.keySet().equals(selectedIds)) throw inconsistent();
        // Do not load every store a large merchant owns for a 50-person page.
        // Fetch assignments for only selected people, then resolve only the
        // referenced store IDs, using the same tenant and ACTIVE predicate.
        List<StoreAssignment> pageAssignments = assignments
            .findAllByMerchantIdAndUserIdInAndActiveTrue(merchantId, userIds);
        var seenPairs = new HashSet<AssignmentKey>();
        Set<UUID> referencedStoreIds = new HashSet<>();
        for (var assignment : pageAssignments) {
            if (assignment == null || !assignment.isActive() || !merchantId.equals(assignment.getMerchantId())
                    || assignment.getUserId() == null || !selectedIds.contains(assignment.getUserId()) || assignment.getStoreId() == null
                    || !seenPairs.add(new AssignmentKey(assignment.getUserId(), assignment.getStoreId()))) throw inconsistent();
            referencedStoreIds.add(assignment.getStoreId());
        }
        Set<UUID> activeStoreIds = new HashSet<>();
        if (!referencedStoreIds.isEmpty()) {
            for (var store : stores.findAllByMerchantIdAndIdInAndStatus(merchantId, referencedStoreIds, StoreStatus.ACTIVE)) {
                if (store == null || !merchantId.equals(store.getMerchantId()) || store.getStatus() != StoreStatus.ACTIVE
                        || !referencedStoreIds.contains(store.getId()) || !activeStoreIds.add(store.getId())) throw inconsistent();
            }
        }
        Map<UUID, List<UUID>> scopedAssignments = pageAssignments.stream()
            .filter(a -> activeStoreIds.contains(a.getStoreId()))
            .collect(Collectors.groupingBy(StoreAssignment::getUserId,
                Collectors.mapping(StoreAssignment::getStoreId, Collectors.toList())));

        List<OperatorRosterEntry> entries = selected.stream()
            .map(row -> {
                PosUser user = pageUsers.get(row.getUserId());
                // A corrupted membership without a POS user is never turned
                // into fabricated identity data or a successful roster.
                if (user == null) throw inconsistent();
                boolean allStores = !RolePermissionPolicy.requiresStoreAssignment(row.getRole());
                List<UUID> storeIds = allStores ? List.of()
                    : scopedAssignments.getOrDefault(row.getUserId(), List.of())
                        .stream().distinct().sorted().toList();
                return new OperatorRosterEntry(user.getId(), user.getDisplayName(),
                    row.getRole(), user.isActive(), allStores, storeIds);
            }).toList();
        return new OperatorRosterResponse(merchantId, entries, next);
    }

    private record AssignmentKey(UUID user, UUID store) {}

    private static void validateMemberships(List<MerchantMembership> rows, UUID merchant, UUID after, int limit) {
        if (rows == null || rows.size() > limit) throw inconsistent();
        UUID previous = after;
        for (var row : rows) {
            if (row == null || row.getUserId() == null || !row.isActive()
                    || !merchant.equals(row.getMerchantId()) || row.getRole() == null
                    || (previous != null && uuidCompare(row.getUserId(), previous) <= 0)) throw inconsistent();
            previous = row.getUserId();
        }
    }

    private static int uuidCompare(UUID left, UUID right) {
        int upper = Long.compareUnsigned(left.getMostSignificantBits(), right.getMostSignificantBits());
        return upper != 0 ? upper : Long.compareUnsigned(left.getLeastSignificantBits(), right.getLeastSignificantBits());
    }

    private static IllegalStateException inconsistent() {
        return new IllegalStateException("Inconsistent operator roster");
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("POS access denied");
    }
}
