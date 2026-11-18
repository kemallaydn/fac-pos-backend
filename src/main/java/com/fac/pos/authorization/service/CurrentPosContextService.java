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

        List<MerchantScope> permitted = memberships.findAllByUserIdAndActiveTrue(userId).stream()
            .filter(m -> RolePermissionPolicy.allows(m.getRole(), PosPermission.READ_CATALOG))
            .flatMap(m -> merchants.findByIdAndStatus(m.getMerchantId(), MerchantStatus.ACTIVE)
                .stream().flatMap(merchant -> toMerchantScope(m, userId, merchant.getName())))
            // Stable mobile selection order, never security-relevant.
            .sorted(Comparator.comparing(MerchantScope::name).thenComparing(MerchantScope::id))
            .toList();
        return new CurrentPosContextResponse(userId, List.copyOf(permitted));
    }

    private java.util.stream.Stream<MerchantScope> toMerchantScope(
            MerchantMembership membership, UUID userId, String merchantName) {
        UUID merchantId = membership.getMerchantId();
        boolean assignedOnly = RolePermissionPolicy.requiresStoreAssignment(membership.getRole());

        List<Store> authorizedStores = assignedOnly
            ? stores.findActiveAssignedStores(merchantId, userId, StoreStatus.ACTIVE)
            : stores.findAllByMerchantIdAndStatus(merchantId, StoreStatus.ACTIVE);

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
}
