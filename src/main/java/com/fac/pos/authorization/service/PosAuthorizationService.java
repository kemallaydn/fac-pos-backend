package com.fac.pos.authorization.service;

import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.authorization.repository.StoreAssignmentRepository;
import com.fac.pos.merchant.entity.MerchantStatus;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.StoreStatus;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.repository.TerminalRepository;
import com.fac.pos.terminal.repository.TerminalActivationRepository;
import com.fac.pos.terminal.repository.TrustedTerminalDeviceKeyRepository;
import java.time.Instant;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * POS-specific authorization layer. Trusted identityId must come from an
 * authenticated server-side identity-login principal, never a client header.
 * No endpoints are exposed until identity-login integration is verified.
 */
@Service
public class PosAuthorizationService {
    private final PosUserRepository users;
    private final MerchantRepository merchants;
    private final StoreRepository stores;
    private final TerminalRepository terminals;
    private final MerchantMembershipRepository memberships;
    private final StoreAssignmentRepository assignments;
    private final TerminalActivationRepository activationRecords;
    private final TrustedTerminalDeviceKeyRepository trustedKeys;

    public PosAuthorizationService(
            PosUserRepository users,
            MerchantRepository merchants,
            StoreRepository stores,
            TerminalRepository terminals,
            MerchantMembershipRepository memberships,
            StoreAssignmentRepository assignments,
            TerminalActivationRepository activationRecords,
            TrustedTerminalDeviceKeyRepository trustedKeys) {
        this.users = users;
        this.merchants = merchants;
        this.stores = stores;
        this.terminals = terminals;
        this.memberships = memberships;
        this.assignments = assignments;
        this.activationRecords = activationRecords;
        this.trustedKeys = trustedKeys;
    }

    @Transactional(readOnly = true)
    public AuthorizedStore requireStorePermission(
            String authenticatedIdentityId, UUID merchantId, UUID storeId, PosPermission permission) {
        if (authenticatedIdentityId == null || authenticatedIdentityId.isBlank()
                || merchantId == null || storeId == null || permission == null) {
            throw denied();
        }

        PosUser user = users.findByIdentityIdAndActiveTrue(authenticatedIdentityId)
            .orElseThrow(PosAuthorizationService::denied);
        merchants.findByIdAndStatus(merchantId, MerchantStatus.ACTIVE)
            .orElseThrow(PosAuthorizationService::denied);
        stores.findByIdAndMerchantIdAndStatus(storeId, merchantId, StoreStatus.ACTIVE)
            .orElseThrow(PosAuthorizationService::denied);

        MerchantMembership membership = memberships
            .findByMerchantIdAndUserIdAndActiveTrue(merchantId, user.getId())
            .orElseThrow(PosAuthorizationService::denied);
        MerchantRole role = membership.getRole();

        if (!RolePermissionPolicy.allows(role, permission)) {
            throw denied();
        }
        if (RolePermissionPolicy.requiresStoreAssignment(role)
                && !assignments.existsByMerchantIdAndStoreIdAndUserIdAndActiveTrue(
                    merchantId, storeId, user.getId())) {
            throw denied();
        }
        return new AuthorizedStore(user.getId(), merchantId, storeId, role);
    }

    @Transactional(readOnly = true)
    public AuthorizedStore requireActiveTerminalForSale(
            String authenticatedIdentityId, UUID merchantId, UUID storeId, UUID terminalId) {
        AuthorizedStore scope = requireStorePermission(
            authenticatedIdentityId, merchantId, storeId, PosPermission.SELL);
        if (terminalId == null) {
            throw denied();
        }
        terminals.findByIdAndMerchantIdAndStoreIdAndStatus(
                terminalId, merchantId, storeId, TerminalStatus.ACTIVE)
            .orElseThrow(PosAuthorizationService::denied);

        // Terminal ACTIVE alone is not sufficient. A tenant-bound activation
        // record, the exact still-unrevoked key, and unexpired credentials
        // must remain present on EVERY authorized financial operation.
        var activation = activationRecords.findByMerchantIdAndStoreIdAndTerminalId(
            merchantId, storeId, terminalId).orElseThrow(PosAuthorizationService::denied);
        var key = trustedKeys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
            merchantId, storeId, terminalId).orElseThrow(PosAuthorizationService::denied);
        Instant now = Instant.now();
        if (!activation.getTrustedKeyId().equals(key.getId())
                || now.isBefore(activation.getActivatedAt())
                || !now.isBefore(activation.getCredentialExpiresAt())
                || now.isBefore(key.getAttestedAt())
                || !now.isBefore(key.getExpiresAt())) throw denied();
        return scope;
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("POS access denied");
    }

    public record AuthorizedStore(UUID userId, UUID merchantId, UUID storeId, MerchantRole role) {}
}
