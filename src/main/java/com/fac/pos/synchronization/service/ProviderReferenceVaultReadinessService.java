package com.fac.pos.synchronization.service;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owner-only, read-only store inventory. Useful for a staged V2 migration,
 * but NEVER evidence of GLOBAL V1 key retirement eligibility.
 */
@Service
public class ProviderReferenceVaultReadinessService {
    private final PosAuthorizationService authorization;
    private final ProviderReferenceVaultRepository repository;
    private final boolean enabled;

    @Autowired
    public ProviderReferenceVaultReadinessService(PosAuthorizationService authorization,
            ProviderReferenceVaultRepository repository,
            @Value("${fac.pos.sales.provider-reference-readiness-enabled:false}") boolean enabled) {
        this.authorization = Objects.requireNonNull(authorization);
        this.repository = Objects.requireNonNull(repository);
        this.enabled = enabled;
    }

    @Transactional(readOnly = true)
    public StoreReadiness inspect(String verifiedIdentityId, UUID merchantId, UUID storeId) {
        if (!enabled) throw denied();
        if (merchantId == null || storeId == null) {
            throw new IllegalArgumentException("Store scope required");
        }
        var actor = authorization.requireStorePermission(
            verifiedIdentityId, merchantId, storeId, PosPermission.MANAGE_TERMINALS);
        if (actor.role() != MerchantRole.OWNER) throw denied();

        long versionOneOnly = repository.countVersionOneMissingV2(merchantId, storeId);
        long versionTwo = repository.countVersionTwo(merchantId, storeId);
        long unencrypted = repository.countVerifiedWithoutEscrow(merchantId, storeId);
        // Even 0 legacy rows does NOT prove the whole deployment's V1 key
        // is safe to remove. Other stores and old writer configurations exist.
        return new StoreReadiness(merchantId, storeId,
            versionOneOnly, versionTwo, unencrypted, false);
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Vault migration inventory denied");
    }

    public record StoreReadiness(UUID merchantId, UUID storeId,
        long versionOneWithoutV2, long versionTwoRecords,
        long verifiedWithoutEscrow, boolean globalV1RetirementAuthorized) {}
}
