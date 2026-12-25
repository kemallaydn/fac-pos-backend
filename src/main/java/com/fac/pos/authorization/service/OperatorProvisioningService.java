package com.fac.pos.authorization.service;

import com.aes.identitylogin.core.model.LocalLoginMethod;
import com.aes.identitylogin.core.model.LocalMethodType;
import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.port.IdentityStore;
import com.aes.identitylogin.core.port.LocalMethodStore;
import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.entity.StoreAssignment;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.authorization.repository.StoreAssignmentRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.entity.StoreStatus;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Internal-only OWNER-authorized provisioning of a CASHIER or AUDITOR.
 *
 * No registration, CLI, HTTP or scheduling entrypoint is exposed. A future
 * reviewed adapter must supply actorIdentityId from a verified server-side
 * principal, never from request JSON or headers. Default OFF.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.provisioning",
    name = "operator-provisioning-enabled", havingValue = "true")
public class OperatorProvisioningService {
    private static final int MAX_STORES = 16;

    private final IdentityStore identities;
    private final LocalMethodStore localMethods;
    private final PosUserRepository users;
    private final StoreRepository stores;
    private final MerchantMembershipRepository memberships;
    private final StoreAssignmentRepository assignments;
    private final OwnerMembershipService ownerMemberships;
    private final PosAuditService audit;

    public OperatorProvisioningService(
            IdentityStore identities, LocalMethodStore localMethods,
            PosUserRepository users, StoreRepository stores,
            MerchantMembershipRepository memberships,
            StoreAssignmentRepository assignments,
            OwnerMembershipService ownerMemberships, PosAuditService audit) {
        this.identities = identities;
        this.localMethods = localMethods;
        this.users = users;
        this.stores = stores;
        this.memberships = memberships;
        this.assignments = assignments;
        this.ownerMemberships = ownerMemberships;
        this.audit = audit;
    }

    /**
     * Transactional: if membership, store or audit fails, the new POS user
     * and all assignments roll back together.
     */
    @Transactional
    public ProvisionedOperator provision(ProvisionOperator command) {
        if (command == null
                || command.merchantId() == null
                || command.role() == null
                || (command.role() != MerchantRole.CASHIER
                    && command.role() != MerchantRole.AUDITOR)
                || invalid(command.actorIdentityId(), 64)
                || invalid(command.targetIdentityId(), 64)
                || invalid(command.displayName(), 160)
                || invalid(command.approvalReference(), 128)
                || command.storeIds() == null
                || command.storeIds().isEmpty()
                || command.storeIds().size() > MAX_STORES
                || command.storeIds().stream().anyMatch(id -> id == null)
                || new HashSet<>(command.storeIds()).size() != command.storeIds().size()) {
            throw denied();
        }
        if (command.actorIdentityId().equals(command.targetIdentityId())) {
            // No self-provisioning or implicit privilege escalation.
            throw denied();
        }

        // Admit and lock the owner before probing target identities or stores.
        UUID actorId = ownerMemberships.authorizeProvisioning(
            command.actorIdentityId(), command.merchantId());
        if (actorId == null) throw denied();

        identities.findById(command.targetIdentityId())
            .filter(LoginIdentity::isActive)
            .filter(identity -> command.targetIdentityId().equals(identity.id()))
            .orElseThrow(OperatorProvisioningService::denied);
        localMethods.findByIdentityIdAndType(command.targetIdentityId(), LocalMethodType.EMAIL)
            .filter(LocalLoginMethod::verified)
            .filter(method -> command.targetIdentityId().equals(method.identityId())
                && method.methodType() == LocalMethodType.EMAIL)
            .filter(method -> method.passwordHash() != null
                && !method.passwordHash().isBlank())
            .orElseThrow(OperatorProvisioningService::denied);

        // All stores must already be ACTIVE and belong to the same merchant.
        List<Store> scopedStores = command.storeIds().stream()
            .map(id -> stores.findByIdAndMerchantIdAndStatus(
                id, command.merchantId(), StoreStatus.ACTIVE)
                .filter(store -> id.equals(store.getId())
                    && command.merchantId().equals(store.getMerchantId())
                    && store.getStatus() == StoreStatus.ACTIVE)
                .orElseThrow(OperatorProvisioningService::denied))
            .toList();

        PosUser user = users.findByIdentityId(command.targetIdentityId())
            .map(existing -> {
                if (!existing.isActive() || existing.getId() == null
                        || actorId.equals(existing.getId())
                        || !command.targetIdentityId().equals(existing.getIdentityId())) throw denied();
                // A POS user is shared across merchants: NEVER change its
                // global display name as a side effect of membership creation.
                return existing;
            })
            .orElseGet(() -> {
                UUID userId = UUID.randomUUID();
                PosUser saved = users.saveAndFlush(new PosUser(userId,
                    command.targetIdentityId(), command.displayName(), Instant.now()));
                if (saved == null || !userId.equals(saved.getId()) || !saved.isActive()
                        || !command.targetIdentityId().equals(saved.getIdentityId())
                        || !command.displayName().equals(saved.getDisplayName())) throw denied();
                return saved;
            });

        // The existing membership service locks the merchant row and checks
        // an ACTIVE shared identity, POS user and OWNER actor; never bypass it.
        ownerMemberships.grant(command.actorIdentityId(),
            command.merchantId(), user.getId(), command.role());
        // Flush parent membership before inserting children with composite FKs.
        memberships.flush();

        for (Store store : scopedStores) {
            assignments.save(new StoreAssignment(UUID.randomUUID(),
                command.merchantId(), store.getId(), user.getId(), Instant.now()));
            audit.record(command.merchantId(), store.getId(), null, actorId,
                "STORE_ASSIGNED", user.getId(), null);
        }
        audit.record(command.merchantId(), null, null, actorId,
            "OPERATOR_PROVISIONED", user.getId(), command.approvalReference());
        // Enforce composite FK and audit constraint failures inside this TX.
        assignments.flush();
        return new ProvisionedOperator(user.getId(), command.merchantId(),
            command.role(), List.copyOf(command.storeIds()));
    }

    private static boolean invalid(String value, int maxLength) {
        return value == null || value.isBlank()
            || value.length() > maxLength || !value.equals(value.strip())
            || value.chars().anyMatch(Character::isISOControl);
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("POS access denied");
    }

    public record ProvisionOperator(
        String actorIdentityId, UUID merchantId, String targetIdentityId,
        String displayName, MerchantRole role, List<UUID> storeIds,
        String approvalReference
    ) {}

    public record ProvisionedOperator(
        UUID userId, UUID merchantId, MerchantRole role, List<UUID> storeIds
    ) {}
}
