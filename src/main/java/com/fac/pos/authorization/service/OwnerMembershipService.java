package com.fac.pos.authorization.service;

import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.port.IdentityStore;
import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.MerchantStatus;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Only an active OWNER may change memberships. No HTTP entrypoint is exposed. */
@Service
public class OwnerMembershipService {
    private final MerchantRepository merchants;
    private final PosUserRepository users;
    private final MerchantMembershipRepository memberships;
    private final IdentityStore identities;
    private final PosAuditService audit;

    public OwnerMembershipService(MerchantRepository merchants, PosUserRepository users,
            MerchantMembershipRepository memberships, IdentityStore identities, PosAuditService audit) {
        this.merchants = merchants;
        this.users = users;
        this.memberships = memberships;
        this.identities = identities;
        this.audit = audit;
    }

    @Transactional
    public void grant(String actorIdentityId, UUID merchantId, UUID targetUserId, MerchantRole role) {
        if (role == null || targetUserId == null) throw denied();
        UUID actorId = requireOwnerWithMerchantLock(actorIdentityId, merchantId);
        PosUser target = users.findById(targetUserId).filter(PosUser::isActive)
            .orElseThrow(OwnerMembershipService::denied);
        identities.findById(target.getIdentityId()).filter(LoginIdentity::isActive)
            .orElseThrow(OwnerMembershipService::denied);
        if (memberships.findByMerchantIdAndUserId(merchantId, targetUserId).isPresent()) {
            throw new IllegalStateException("Membership already exists; use a role change");
        }
        memberships.save(new MerchantMembership(UUID.randomUUID(), merchantId,
            targetUserId, role, Instant.now()));
        audit.record(merchantId, null, null, actorId, "MEMBERSHIP_GRANTED", targetUserId, null);
    }

    @Transactional
    public void changeRole(String actorIdentityId, UUID merchantId, UUID targetUserId, MerchantRole newRole) {
        if (newRole == null || targetUserId == null) throw denied();
        UUID actorId = requireOwnerWithMerchantLock(actorIdentityId, merchantId);
        MerchantMembership target = memberships.findByMerchantIdAndUserIdAndActiveTrue(
            merchantId, targetUserId).orElseThrow(OwnerMembershipService::denied);
        if (target.getRole() == newRole) return;
        guardLastOwner(merchantId, target);
        target.changeRole(newRole, Instant.now());
        audit.record(merchantId, null, null, actorId, "MEMBERSHIP_ROLE_CHANGED", targetUserId, null);
    }

    @Transactional
    public void deactivate(String actorIdentityId, UUID merchantId, UUID targetUserId) {
        if (targetUserId == null) throw denied();
        UUID actorId = requireOwnerWithMerchantLock(actorIdentityId, merchantId);
        MerchantMembership target = memberships.findByMerchantIdAndUserIdAndActiveTrue(
            merchantId, targetUserId).orElseThrow(OwnerMembershipService::denied);
        guardLastOwner(merchantId, target);
        target.deactivate(Instant.now());
        audit.record(merchantId, null, null, actorId, "MEMBERSHIP_DEACTIVATED", targetUserId, null);
    }

    private UUID requireOwnerWithMerchantLock(String actorIdentityId, UUID merchantId) {
        if (actorIdentityId == null || actorIdentityId.isBlank() || merchantId == null) throw denied();
        identities.findById(actorIdentityId).filter(LoginIdentity::isActive)
            .orElseThrow(OwnerMembershipService::denied);
        merchants.lockByIdAndStatus(merchantId, MerchantStatus.ACTIVE)
            .orElseThrow(OwnerMembershipService::denied);
        PosUser actor = users.findByIdentityIdAndActiveTrue(actorIdentityId)
            .orElseThrow(OwnerMembershipService::denied);
        MerchantMembership membership = memberships.findByMerchantIdAndUserIdAndActiveTrue(
            merchantId, actor.getId()).orElseThrow(OwnerMembershipService::denied);
        if (membership.getRole() != MerchantRole.OWNER) throw denied();
        return actor.getId();
    }

    private void guardLastOwner(UUID merchantId, MerchantMembership member) {
        if (member.getRole() == MerchantRole.OWNER
                && memberships.countByMerchantIdAndRoleAndActiveTrue(merchantId, MerchantRole.OWNER) <= 1) {
            throw new IllegalStateException("Cannot remove the last active OWNER");
        }
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("POS access denied");
    }
}
