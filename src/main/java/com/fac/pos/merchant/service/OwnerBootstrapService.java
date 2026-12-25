package com.fac.pos.merchant.service;

import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.port.IdentityStore;
import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantMembership;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.merchant.entity.Merchant;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.store.entity.StoreStatus;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Offline operator-only first-OWNER provisioning. No HTTP/CLI entrypoint is exposed.
 * The feature is disabled by default. The caller MUST verify out-of-band approval.
 * Never expose this service through a user-provided "bootstrap" endpoint.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.provisioning", name = "owner-bootstrap-enabled",
        havingValue = "true")
public class OwnerBootstrapService {
    private final IdentityStore identities;
    private final MerchantRepository merchants;
    private final StoreRepository stores;
    private final PosUserRepository users;
    private final MerchantMembershipRepository memberships;
    private final PosAuditService audit;
    private final Clock clock;

    public OwnerBootstrapService(IdentityStore identities, MerchantRepository merchants,
            StoreRepository stores, PosUserRepository users,
            MerchantMembershipRepository memberships, PosAuditService audit) {
        this.identities = identities;
        this.merchants = merchants;
        this.stores = stores;
        this.users = users;
        this.memberships = memberships;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    @Transactional
    public BootstrapResult provision(OwnerBootstrapCommand command) {
        if (command == null) throw new IllegalArgumentException("Bootstrap command required");
        validate("merchantCode", command.merchantCode(), 40);
        validate("merchantName", command.merchantName(), 200);
        validate("storeCode", command.storeCode(), 40);
        validate("storeName", command.storeName(), 200);
        validate("identityId", command.identityId(), 64);
        validate("displayName", command.displayName(), 160);
        validate("approvalReference", command.approvalReference(), 128);

        LoginIdentity identity = identities.findById(command.identityId())
            .filter(LoginIdentity::isActive)
            .filter(candidate -> command.identityId().equals(candidate.id()))
            .orElseThrow(() -> new IllegalStateException("An existing active identity is required"));
        if (merchants.existsByCode(command.merchantCode())) {
            throw new IllegalStateException("Merchant already provisioned");
        }

        Optional<PosUser> existing = users.findByIdentityId(identity.id());
        if (existing.isPresent() && (!existing.get().isActive()
                || existing.get().getId() == null
                || !identity.id().equals(existing.get().getIdentityId()))) {
            throw integrityFailure();
        }

        Instant now = clock.instant();
        UUID merchantId = UUID.randomUUID();
        Merchant merchant = merchants.saveAndFlush(new Merchant(
            merchantId, command.merchantCode(), command.merchantName(), now));
        if (merchant == null || !merchantId.equals(merchant.getId()) || !merchant.isActive()
                || !command.merchantCode().equals(merchant.getCode())
                || !command.merchantName().equals(merchant.getName())) throw integrityFailure();
        PosUser user = existing.orElseGet(() -> {
            UUID userId = UUID.randomUUID();
            PosUser saved = users.saveAndFlush(new PosUser(
                userId, identity.id(), command.displayName(), now));
            if (saved == null || !userId.equals(saved.getId()) || !saved.isActive()
                    || !identity.id().equals(saved.getIdentityId())
                    || !command.displayName().equals(saved.getDisplayName())) throw integrityFailure();
            return saved;
        });
        UUID storeId = UUID.randomUUID();
        Store store = stores.saveAndFlush(new Store(storeId, merchantId,
            command.storeCode(), command.storeName(), now));
        if (store == null || !storeId.equals(store.getId())
                || !merchantId.equals(store.getMerchantId()) || store.getStatus() != StoreStatus.ACTIVE
                || !command.storeCode().equals(store.getCode())
                || !command.storeName().equals(store.getName())) throw integrityFailure();
        UUID membershipId = UUID.randomUUID();
        MerchantMembership membership = memberships.saveAndFlush(new MerchantMembership(
            membershipId, merchantId, user.getId(), MerchantRole.OWNER, now));
        if (membership == null || !membershipId.equals(membership.getId())
                || !merchantId.equals(membership.getMerchantId())
                || !user.getId().equals(membership.getUserId()) || !membership.isActive()
                || membership.getRole() != MerchantRole.OWNER) throw integrityFailure();
        audit.record(merchant.getId(), store.getId(), null, null, "OWNER_BOOTSTRAPPED",
            user.getId(), command.approvalReference());
        return new BootstrapResult(merchant.getId(), store.getId(), user.getId());
    }

    private static IllegalStateException integrityFailure() {
        return new IllegalStateException("Owner bootstrap integrity check failed");
    }

    private static void validate(String field, String input, int maxLength) {
        if (input == null || input.isBlank() || input.length() > maxLength
                || !input.equals(input.strip()) || input.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(field + " has an invalid value");
        }
    }

    public record OwnerBootstrapCommand(String merchantCode, String merchantName,
            String storeCode, String storeName, String identityId, String displayName,
            String approvalReference) {}
    public record BootstrapResult(UUID merchantId, UUID storeId, UUID ownerUserId) {}
}
