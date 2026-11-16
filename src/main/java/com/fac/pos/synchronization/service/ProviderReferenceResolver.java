package com.fac.pos.synchronization.service;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import com.fac.pos.synchronization.repository.SaleProviderReferenceBindingRepository;
import com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Trusted internal-only reference resolution for future authenticated read-only
 * provider inquiries. NEVER wire this to an HTTP controller or log its result.
 * The caller is independently authorized, and the case must remain OPEN.
 */
@Service
public class ProviderReferenceResolver {
    private final PosAuthorizationService authorization;
    private final SaleReconciliationCaseRepository cases;
    private final SaleIdempotencyKeyRepository saleKeys;
    private final SaleProviderReferenceBindingRepository bindings;
    private final ProviderReferenceVault vault;
    private final boolean enabled;

    @Autowired
    public ProviderReferenceResolver(PosAuthorizationService authorization,
            SaleReconciliationCaseRepository cases,
            SaleIdempotencyKeyRepository saleKeys,
            SaleProviderReferenceBindingRepository bindings,
            ProviderReferenceVault vault,
            @Value("${fac.pos.sales.provider-reference-resolution-enabled:false}") boolean enabled) {
        this(authorization, cases, saleKeys, bindings, vault, enabled);
    }

    ProviderReferenceResolver(PosAuthorizationService authorization,
            SaleReconciliationCaseRepository cases,
            SaleIdempotencyKeyRepository saleKeys,
            SaleProviderReferenceBindingRepository bindings,
            ProviderReferenceVault vault, boolean enabled) {
        this.authorization = Objects.requireNonNull(authorization);
        this.cases = Objects.requireNonNull(cases);
        this.saleKeys = Objects.requireNonNull(saleKeys);
        this.bindings = Objects.requireNonNull(bindings);
        this.vault = Objects.requireNonNull(vault);
        this.enabled = enabled;
    }

    /**
     * Requires an OPEN reconciliation case and VIEW_REPORTS authorization.
     * No provider I/O occurs. A missing verified provider binding gives empty;
     * malformed scope or missing/tampered vault ciphertext fails closed.
     */
    @Transactional(readOnly = true)
    public Optional<String> resolveForInternalInquiry(String verifiedIdentityId,
            UUID merchantId, UUID storeId, UUID caseId, Kind kind) {
        if (!enabled || !vault.available()) throw denied();
        if (merchantId == null || storeId == null || caseId == null || kind == null) {
            throw new IllegalArgumentException("Invalid provider lookup scope");
        }

        authorization.requireStorePermission(verifiedIdentityId,
            merchantId, storeId, PosPermission.VIEW_REPORTS);
        var record = cases.findByMerchantIdAndStoreIdAndId(merchantId, storeId, caseId)
            .orElseThrow(ProviderReferenceResolver::denied);
        if (!merchantId.equals(record.getMerchantId())
                || !storeId.equals(record.getStoreId())
                || record.getStatus() != SaleReconciliationCase.Status.OPEN) {
            throw denied();
        }
        var sale = saleKeys.findById(record.getSaleKeyId())
            .orElseThrow(ProviderReferenceResolver::denied);
        if (!merchantId.equals(sale.getMerchantId())
                || !storeId.equals(sale.getStoreId())
                || !record.getTerminalId().equals(sale.getTerminalId())
                || !record.getSaleKeyId().equals(sale.getId())) throw denied();

        var binding = bindings.findByMerchantIdAndSaleKeyIdAndProviderKind(
            merchantId, sale.getId(), kind);
        if (binding.isEmpty()) return Optional.empty();
        var trusted = binding.get();
        if (!merchantId.equals(trusted.getMerchantId())
                || !storeId.equals(trusted.getStoreId())
                || !record.getTerminalId().equals(trusted.getTerminalId())
                || !sale.getId().equals(trusted.getSaleKeyId())
                || kind != trusted.getProviderKind()) throw denied();

        // A provider adapter may consume this ONLY in server memory, in a
        // separate read-only status inquiry. NEVER return raw ref to UI/REST.
        return Optional.of(vault.resolveForTrustedInquiry(trusted));
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Provider reference resolution denied");
    }
}
