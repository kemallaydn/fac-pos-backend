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
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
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
            .orElseThrow(() -> new IllegalStateException("An existing active identity is required"));
        if (merchants.existsByCode(command.merchantCode())) {
            throw new IllegalStateException("Merchant already provisioned");
        }

        Instant now = clock.instant();
        Merchant merchant = merchants.saveAndFlush(new Merchant(
            UUID.randomUUID(), command.merchantCode(), command.merchantName(), now));
        PosUser user = users.findByIdentityIdAndActiveTrue(identity.id())
            .orElseGet(() -> users.saveAndFlush(
                new PosUser(UUID.randomUUID(), identity.id(), command.displayName(), now)));
        Store store = stores.saveAndFlush(new Store(UUID.randomUUID(), merchant.getId(),
            command.storeCode(), command.storeName(), now));
        memberships.saveAndFlush(new MerchantMembership(UUID.randomUUID(), merchant.getId(),
            user.getId(), MerchantRole.OWNER, now));
        audit.record(merchant.getId(), store.getId(), null, null, "OWNER_BOOTSTRAPPED",
            user.getId(), command.approvalReference());
        return new BootstrapResult(merchant.getId(), store.getId(), user.getId());
    }

    private static void validate(String field, String input, int maxLength) {
        if (input == null || input.isBlank() || input.length() > maxLength
                || !input.equals(input.strip())) {
            throw new IllegalArgumentException(field + " has an invalid value");
        }
    }

    public record OwnerBootstrapCommand(String merchantCode, String merchantName,
            String storeCode, String storeName, String identityId, String displayName,
            String approvalReference) {}
    public record BootstrapResult(UUID merchantId, UUID storeId, UUID ownerUserId) {}
}
