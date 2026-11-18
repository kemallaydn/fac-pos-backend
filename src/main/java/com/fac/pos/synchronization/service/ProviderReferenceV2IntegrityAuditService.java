package com.fac.pos.synchronization.service;

import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import com.fac.pos.synchronization.port.ProviderReferenceAuditAuthority;
import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository;
import com.fac.pos.synchronization.repository.SaleProviderReferenceBindingRepository;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bounded, server-internal recovery probe. The provider reference is briefly
 * decrypted ONLY to authenticate its AES-GCM tag and binding AAD; the clear
 * reference NEVER leaves this method or reaches a response/log.
 *
 * Each page is a repeatable-read snapshot, but MULTIPLE pages do NOT share
 * one snapshot. This tool cannot authorize global key retirement.
 */
@Service
public class ProviderReferenceV2IntegrityAuditService {
    private final ProviderReferenceAuditAuthority authority;
    private final ProviderReferenceVaultRepository vaultRepository;
    private final SaleProviderReferenceBindingRepository bindings;
    private final ProviderReferenceCipherV2 cipherV2;
    private final ProviderReferenceV2AuditTrail trail;
    private final boolean enabled;

    @Autowired
    public ProviderReferenceV2IntegrityAuditService(
            ProviderReferenceAuditAuthority authority,
            ProviderReferenceVaultRepository vaultRepository,
            SaleProviderReferenceBindingRepository bindings,
            ProviderReferenceCipherV2 cipherV2, ProviderReferenceV2AuditTrail trail,
            @Value("${fac.pos.sales.provider-v2-integrity-audit-enabled:false}") boolean enabled) {
        this.authority = Objects.requireNonNull(authority);
        this.vaultRepository = Objects.requireNonNull(vaultRepository);
        this.bindings = Objects.requireNonNull(bindings);
        this.cipherV2 = Objects.requireNonNull(cipherV2);
        this.trail = Objects.requireNonNull(trail);
        this.enabled = enabled;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page inspectPage(String verifiedIdentityId, UUID afterBindingId, int pageSize) {
        if (!enabled) throw denied();
        if (verifiedIdentityId == null || verifiedIdentityId.isBlank()
                || verifiedIdentityId.length() > 256) throw denied();
        if (pageSize < 1 || pageSize > 100) {
            throw new IllegalArgumentException("Provider reference audit page must be 1 to 100");
        }
        // Missing audit key is itself a safety failure. Global scans MUST
        // never continue when access evidence cannot be persisted.
        if (!trail.available()) {
            throw new IllegalStateException("Provider V2 audit trail unavailable");
        }
        UUID scanId = UUID.randomUUID();
        try {
            authority.requireSecurityAuditor(verifiedIdentityId);
        } catch (RuntimeException deniedOrUnavailable) {
            // Claimed identity is HMAC pseudonymized and marked UNVERIFIED.
            // This record is written without scanning any vendor data.
            trail.record(scanId, verifiedIdentityId, afterBindingId,
                ProviderReferenceV2AuditTrail.Outcome.DENIED, pageSize, 0);
            throw denied();
        }
        if (!cipherV2.available()) {
            trail.record(scanId, verifiedIdentityId, afterBindingId,
                ProviderReferenceV2AuditTrail.Outcome.FAILED, pageSize, 0);
            throw new IllegalStateException("Provider V2 audit key unavailable");
        }

        // REQUIRES_NEW audit transactions persist independent of this
        // repeatable-read, read-only page transaction and its eventual rollback.
        trail.record(scanId, verifiedIdentityId, afterBindingId,
            ProviderReferenceV2AuditTrail.Outcome.STARTED, pageSize, 0);
        Page result;
        try {
            result = inspectAuthorizedPage(afterBindingId, pageSize);
        } catch (RuntimeException scanFailure) {
            trail.record(scanId, verifiedIdentityId, afterBindingId,
                ProviderReferenceV2AuditTrail.Outcome.FAILED, pageSize, 0);
            throw integrityFailed();
        }
        // Outside the scan try/catch: if SUCCEEDED persistence itself fails,
        // never forge a FAILED scan record for a page that was already read.
        // The existing STARTED-without-terminal event signals investigation.
        trail.record(scanId, verifiedIdentityId, afterBindingId,
            ProviderReferenceV2AuditTrail.Outcome.SUCCEEDED, pageSize, result.examined());
        return result;
    }

    private Page inspectAuthorizedPage(UUID afterBindingId, int pageSize) {
        List<ProviderReferenceVaultRepository.V2AuditRow> page =
            vaultRepository.listVersionTwoAuditPage(afterBindingId, pageSize + 1);
        if (page.size() > pageSize + 1) {
            throw new IllegalStateException("Provider V2 audit page limit violated");
        }
        int count = Math.min(pageSize, page.size());
        List<ProviderReferenceVaultRepository.V2AuditRow> checked = page.subList(0, count);
        List<UUID> ids = checked.stream()
            .map(ProviderReferenceVaultRepository.V2AuditRow::bindingId).toList();

        var byId = new HashMap<UUID, SaleProviderReferenceBinding>();
        bindings.findAllById(ids).forEach(binding -> {
            if (byId.put(binding.getId(), binding) != null) {
                throw integrityFailed();
            }
        });
        for (var row : checked) {
            var binding = byId.get(row.bindingId());
            if (binding == null || row.keyVersion() != 2
                    || !row.bindingId().equals(binding.getId())
                    || !row.merchantId().equals(binding.getMerchantId())
                    || !row.storeId().equals(binding.getStoreId())
                    || !row.terminalId().equals(binding.getTerminalId())
                    || !row.saleKeyId().equals(binding.getSaleKeyId())
                    || row.providerKind() != binding.getProviderKind()
                    || binding.getProviderIssuer() == null
                    || binding.getReferenceHmacSha256() == null) {
                throw integrityFailed();
            }
            try {
                String reference = cipherV2.open(binding, row.sealed());
                if (reference.isBlank()
                        || reference.chars().anyMatch(Character::isISOControl)
                        || reference.getBytes(StandardCharsets.UTF_8).length > 512) {
                    throw integrityFailed();
                }
                // No reference content or ciphertext in this result.
            } catch (RuntimeException invalidCiphertext) {
                throw integrityFailed();
            }
        }
        UUID next = checked.isEmpty() ? null : checked.getLast().bindingId();
        return new Page(count, next, page.size() > pageSize, false);
    }

    private static IllegalStateException integrityFailed() {
        return new IllegalStateException("Provider V2 integrity verification failed");
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Global provider reference audit denied");
    }

    /**
     * A successful page proves ONLY that page's ciphertext was decryptable.
     * It explicitly cannot authorize removing a key or closing a case.
     */
    public record Page(int examined, UUID nextAfterBindingId,
                       boolean hasMore, boolean v1KeyRetirementAuthorized) {}
}
