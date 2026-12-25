package com.fac.pos.authorization.service;

import com.fac.pos.authorization.dto.response.CurrentPosContextResponse;
import com.fac.pos.authorization.dto.response.CurrentPosContextResponse.MerchantScope;
import com.fac.pos.authorization.dto.response.CurrentPosContextResponse.StoreScope;
import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.MerchantStatus;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.entity.StoreStatus;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.service.PosUserService;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A scoped read-only discovery endpoint, never a POS device permission grant.
 * The identity must be supplied ONLY by the verified starter principal adapter.
 * Store queries always enforce merchant + active status; staff roles also
 * require a currently active store assignment in the database query itself.
 */
@Service
public class CurrentPosContextService {
    private final PosUserService users;
    private final MerchantMembershipRepository memberships;
    private final MerchantRepository merchants;
    private final StoreRepository stores;

    public CurrentPosContextService(
            PosUserService users,
            MerchantMembershipRepository memberships,
            MerchantRepository merchants,
            StoreRepository stores) {
        this.users = users;
        this.memberships = memberships;
        this.merchants = merchants;
        this.stores = stores;
    }

    @Transactional(readOnly = true)
    public CurrentPosContextResponse forVerifiedIdentity(String verifiedIdentityId) {
        // Fail closed for unknown/inactive POS user, even with an otherwise valid JWT.
        UUID userId = users.requireActiveUser(verifiedIdentityId).id();

        if (userId == null) throw inconsistentContext();
        var activeMemberships = memberships.findAllByUserIdAndActiveTrue(userId);
        var merchantIds = new HashSet<UUID>();
        for (var membership : activeMemberships) {
            if (membership == null || !userId.equals(membership.getUserId()) || !membership.isActive()
                    || membership.getMerchantId() == null || membership.getRole() == null
                    || !merchantIds.add(membership.getMerchantId())) throw inconsistentContext();
        }
        List<MerchantScope> permitted = activeMemberships.stream()
            .filter(m -> RolePermissionPolicy.allows(m.getRole(), PosPermission.READ_CATALOG))
            .flatMap(m -> merchants.findByIdAndStatus(m.getMerchantId(), MerchantStatus.ACTIVE)
                .stream().flatMap(merchant -> {
                    if (!m.getMerchantId().equals(merchant.getId()) || !merchant.isActive()
                            || !validText(merchant.getName(), 200)) throw inconsistentContext();
                    return toMerchantScope(m, userId, merchant.getName());
                }))
            // Stable mobile selection order, never security-relevant.
            .sorted(Comparator.comparing(MerchantScope::name).thenComparing(MerchantScope::id))
            .toList();
        var globalStoreIds = new HashSet<UUID>();
        for (var merchant : permitted) {
            for (var store : merchant.stores()) {
                if (!globalStoreIds.add(store.id())) throw inconsistentContext();
            }
        }
        return new CurrentPosContextResponse(userId, List.copyOf(permitted));
    }

    private java.util.stream.Stream<MerchantScope> toMerchantScope(
            MerchantMembership membership, UUID userId, String merchantName) {
        UUID merchantId = membership.getMerchantId();
        boolean assignedOnly = RolePermissionPolicy.requiresStoreAssignment(membership.getRole());

        List<Store> authorizedStores = assignedOnly
            ? stores.findActiveAssignedStores(merchantId, userId, StoreStatus.ACTIVE)
            : stores.findAllByMerchantIdAndStatus(merchantId, StoreStatus.ACTIVE);

        var storeIds = new HashSet<UUID>();
        var storeCodes = new HashSet<String>();
        for (var store : authorizedStores) {
            if (store == null || store.getId() == null || !merchantId.equals(store.getMerchantId())
                    || store.getStatus() != StoreStatus.ACTIVE || !validText(store.getCode(), 40)
                    || !validText(store.getName(), 200) || !storeIds.add(store.getId())
                    || !storeCodes.add(store.getCode())) throw inconsistentContext();
        }
        List<StoreScope> result = authorizedStores.stream()
            .map(store -> new StoreScope(store.getId(), store.getCode(), store.getName()))
            .sorted(Comparator.comparing(StoreScope::name).thenComparing(StoreScope::id))
            .toList();

        // A store-assigned role with no active assignments gets no merchant
        // discovery entry either. OWNER/MANAGER may see their empty merchant.
        if (assignedOnly && result.isEmpty()) {
            return java.util.stream.Stream.empty();
        }
        return java.util.stream.Stream.of(new MerchantScope(
            merchantId, merchantName, membership.getRole(), List.copyOf(result)));
    }

    private static boolean validText(String value, int limit) {
        return value != null && !value.isBlank() && value.length() <= limit;
    }

    private static IllegalStateException inconsistentContext() {
        return new IllegalStateException("Inconsistent POS context");
    }
}
