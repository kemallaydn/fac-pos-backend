package com.fac.pos.synchronization.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.synchronization.repository.SaleProviderReferenceBindingRepository;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manually initiated, owner-authorized V1 -> V2 escrow key rotation.
 * No endpoint, scheduler, bulk worker or remote provider I/O exists.
 * A successful V2 write and audit are committed or rolled back together.
 *
 * This DOES NOT retire V1 encryption; future fresh attested bindings still
 * require the V1 write path until a separate audited V2-write cutover.
 */
@Service
public class ProviderReferenceRotationService {
    private final PosAuthorizationService authorization;
    private final SaleProviderReferenceBindingRepository bindings;
    private final ProviderReferenceVault vault;
    private final PosAuditService audit;
    private final boolean enabled;

    @Autowired
    public ProviderReferenceRotationService(
            PosAuthorizationService authorization,
            SaleProviderReferenceBindingRepository bindings,
            ProviderReferenceVault vault, PosAuditService audit,
            @Value("${fac.pos.sales.provider-reference-rotation-enabled:false}") boolean enabled) {
        this.authorization = Objects.requireNonNull(authorization);
        this.bindings = Objects.requireNonNull(bindings);
        this.vault = Objects.requireNonNull(vault);
        this.audit = Objects.requireNonNull(audit);
        this.enabled = enabled;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result rotateForOwner(String verifiedIdentityId, UUID merchantId,
            UUID storeId, UUID bindingId) {
        if (!enabled || !vault.available()) {
            throw denied();
        }
        if (merchantId == null || storeId == null || bindingId == null) {
            throw new IllegalArgumentException("Provider rotation scope required");
        }

        var actor = authorization.requireStorePermission(
            verifiedIdentityId, merchantId, storeId, PosPermission.MANAGE_TERMINALS);
        // Existing permission policy also grants MANAGER privileges. Require
        // OWNER explicitly until dedicated key-management roles are designed.
        if (actor.role() != MerchantRole.OWNER) {
            throw denied();
        }
        var binding = bindings.findById(bindingId)
            .orElseThrow(ProviderReferenceRotationService::denied);
        if (!merchantId.equals(binding.getMerchantId())
                || !storeId.equals(binding.getStoreId())
                || binding.getTerminalId() == null || binding.getSaleKeyId() == null) {
            throw denied();
        }

        boolean created = vault.rewrapVersionTwo(binding, actor.userId());
        if (created) {
            audit.record(merchantId, storeId, binding.getTerminalId(), actor.userId(),
                "PROVIDER_REFERENCE_REWRAPPED_V2", bindingId, null);
        }
        return new Result(bindingId, 2, !created);
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Provider reference rotation denied");
    }

    public record Result(UUID bindingId, int keyVersion, boolean duplicate) {}
}
