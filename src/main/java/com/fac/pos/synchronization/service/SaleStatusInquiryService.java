package com.fac.pos.synchronization.service;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.port.AcquirerStatusProbe;
import com.fac.pos.synchronization.port.ReconciliationProbeContext;
import com.fac.pos.synchronization.port.TmsStatusProbe;
import com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * Internal-only, read-only status inquiry. Acquiring success and TMS acceptance
 * are separate observations and NEVER converted to an automatic sale decision.
 *
 * No @Transactional boundary surrounds provider I/O; no DB locks are held
 * during potentially slow or unavailable external status lookups.
 */
@Service
public class SaleStatusInquiryService {
    private final PosAuthorizationService authorization;
    private final SaleReconciliationCaseRepository cases;
    private final SaleIdempotencyKeyRepository saleKeys;
    private final AcquirerStatusProbe acquirer;
    private final TmsStatusProbe tms;
    private final boolean enabled;

    @Autowired
    public SaleStatusInquiryService(PosAuthorizationService authorization,
            SaleReconciliationCaseRepository cases, SaleIdempotencyKeyRepository saleKeys,
            AcquirerStatusProbe acquirer, TmsStatusProbe tms,
            @Value("${fac.pos.sales.status-probe-enabled:false}") boolean enabled) {
        this.authorization = Objects.requireNonNull(authorization);
        this.cases = Objects.requireNonNull(cases);
        this.saleKeys = Objects.requireNonNull(saleKeys);
        this.acquirer = Objects.requireNonNull(acquirer);
        this.tms = Objects.requireNonNull(tms);
        this.enabled = enabled;
    }

    /**
     * @param verifiedIdentityId obtained from an authenticated server principal
     * @param caseId             scoped server-owned reconciliation record identifier
     */
    public Inquiry inquire(String verifiedIdentityId, UUID merchantId,
            UUID storeId, UUID caseId) {
        if (!enabled) throw denied();
        if (merchantId == null || storeId == null || caseId == null) {
            throw new IllegalArgumentException("Reconciliation inquiry scope is required");
        }

        // Check authorization BEFORE revealing case existence or calling a provider.
        authorization.requireStorePermission(verifiedIdentityId,
            merchantId, storeId, PosPermission.VIEW_REPORTS);
        var record = cases.findByMerchantIdAndStoreIdAndId(
            merchantId, storeId, caseId).orElseThrow(SaleStatusInquiryService::denied);
        var key = saleKeys.findById(record.getSaleKeyId())
            .orElseThrow(SaleStatusInquiryService::denied);
        if (!merchantId.equals(record.getMerchantId())
                || !merchantId.equals(key.getMerchantId())
                || !storeId.equals(key.getStoreId())
                || !record.getStoreId().equals(key.getStoreId())
                || !record.getTerminalId().equals(key.getTerminalId())
                || !record.getSaleKeyId().equals(key.getId())
                || key.getClientTransactionId() == null) {
            throw denied();
        }
        var scope = new ReconciliationProbeContext(
            merchantId, storeId, record.getTerminalId(), key.getClientTransactionId(), key.getId());

        // Exactly one read-only probe per provider; no transient retry here.
        AcquirerStatusProbe.Observation payment = safePaymentProbe(scope);
        TmsStatusProbe.Observation tmsObservation = safeTmsProbe(scope);

        // A status probe is NOT sufficient proof to close a case, refund or
        // repeat a charge. Even matching observations require manual review.
        return new Inquiry(caseId, payment, tmsObservation, true);
    }

    private AcquirerStatusProbe.Observation safePaymentProbe(ReconciliationProbeContext context) {
        try {
            var observation = acquirer.lookup(context);
            return observation == null ? AcquirerStatusProbe.Observation.UNKNOWN : observation;
        } catch (RuntimeException providerError) {
            // Never expose provider tokens, PAN, raw response body or PII.
            return AcquirerStatusProbe.Observation.UNKNOWN;
        }
    }

    private TmsStatusProbe.Observation safeTmsProbe(ReconciliationProbeContext context) {
        try {
            var observation = tms.lookup(context);
            return observation == null ? TmsStatusProbe.Observation.UNKNOWN : observation;
        } catch (RuntimeException providerError) {
            return TmsStatusProbe.Observation.UNKNOWN;
        }
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("POS reconciliation inquiry denied");
    }

    public record Inquiry(UUID caseId,
            AcquirerStatusProbe.Observation acquiring,
            TmsStatusProbe.Observation tms,
            boolean manualReviewRequired) {}
}
