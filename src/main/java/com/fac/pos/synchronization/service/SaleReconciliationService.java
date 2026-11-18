package com.fac.pos.synchronization.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository;
import com.fac.pos.synchronization.repository.SaleSyncOutboxRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * POS-BE-007 internal-only reconciliation intake. No financial side effects.
 *
 * The first request atomically creates the case, a PENDING metadata-only outbox
 * event and an immutable audit event. Any failure rolls back the whole unit.
 * There is deliberately no worker, replay, provider call or resolution route.
 */
@Service
public class SaleReconciliationService {
    private final PosAuthorizationService authorization;
    private final SaleIdempotencyKeyRepository saleKeys;
    private final SaleReconciliationCaseRepository cases;
    private final SaleSyncOutboxRepository outbox;
    private final PosAuditService audit;
    private final boolean enabled;
    private final Clock clock;

    @Autowired
    public SaleReconciliationService(PosAuthorizationService authorization,
            SaleIdempotencyKeyRepository saleKeys,
            SaleReconciliationCaseRepository cases,
            SaleSyncOutboxRepository outbox,
            PosAuditService audit,
            @Value("${fac.pos.sales.reconciliation-enabled:false}") boolean enabled) {
        this(authorization, saleKeys, cases, outbox, audit, enabled, Clock.systemUTC());
    }

    SaleReconciliationService(PosAuthorizationService authorization,
            SaleIdempotencyKeyRepository saleKeys,
            SaleReconciliationCaseRepository cases,
            SaleSyncOutboxRepository outbox,
            PosAuditService audit, boolean enabled, Clock clock) {
        this.authorization = Objects.requireNonNull(authorization);
        this.saleKeys = Objects.requireNonNull(saleKeys);
        this.cases = Objects.requireNonNull(cases);
        this.outbox = Objects.requireNonNull(outbox);
        this.audit = Objects.requireNonNull(audit);
        this.enabled = enabled;
        this.clock = Objects.requireNonNull(clock);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CaseStatus openCase(String verifiedIdentityId, UUID merchantId, UUID storeId,
            UUID terminalId, UUID clientTransactionId, SaleReconciliationCase.Reason reason) {
        requireEnabled();
        if (merchantId == null || storeId == null || terminalId == null
                || clientTransactionId == null || reason == null) {
            throw new IllegalArgumentException("Valid reconciliation scope and reason required");
        }
        var actor = authorization.requireActiveTerminalForSale(
            verifiedIdentityId, merchantId, storeId, terminalId);
        var key = saleKeys.findByMerchantIdAndClientTransactionId(
            merchantId, clientTransactionId).orElseThrow(SaleReconciliationService::denied);
        if (!storeId.equals(key.getStoreId()) || !terminalId.equals(key.getTerminalId())) {
            throw denied();
        }

        UUID proposedId = UUID.randomUUID();
        Instant now = clock.instant();
        int inserted = cases.insertIfAbsent(proposedId, merchantId, storeId, terminalId,
            key.getId(), actor.userId(), reason.name(), now);
        if (inserted < 0 || inserted > 1) {
            throw new IllegalStateException("Reconciliation case persistence failed");
        }
        var stored = cases.findByMerchantIdAndSaleKeyId(merchantId, key.getId())
            .orElseThrow(() -> new IllegalStateException("Reconciliation case unavailable"));
        if (!storeId.equals(stored.getStoreId()) || !terminalId.equals(stored.getTerminalId())
                || !key.getId().equals(stored.getSaleKeyId())) {
            throw denied();
        }

        if (inserted == 1) {
            // Same JDBC/Spring transaction as case creation. Never publish before commit.
            int saved = outbox.insertPendingIfAbsent(UUID.randomUUID(), merchantId,
                storeId, terminalId, stored.getId(), now);
            if (saved != 1) throw new IllegalStateException("Reconciliation event persistence failed");
            audit.record(merchantId, storeId, terminalId, actor.userId(),
                "SALE_RECONCILIATION_OPENED", stored.getId(), null);
        }

        return toStatus(stored, inserted == 0);
    }

    /**
     * Read-only operator check. Unlike create, it remains available to an
     * authorized VIEW_REPORTS user even when the terminal later becomes
     * suspended/revoked; no financial operation is authorized by this view.
     */
    @Transactional(readOnly = true)
    public CaseStatus viewCase(String verifiedIdentityId, UUID merchantId,
            UUID storeId, UUID caseId) {
        requireEnabled();
        if (merchantId == null || storeId == null || caseId == null) {
            throw new IllegalArgumentException("Case scope required");
        }
        authorization.requireStorePermission(verifiedIdentityId, merchantId,
            storeId, PosPermission.VIEW_REPORTS);
        var stored = cases.findByMerchantIdAndStoreIdAndId(merchantId, storeId, caseId)
            .orElseThrow(SaleReconciliationService::denied);
        return toStatus(stored, false);
    }

    private CaseStatus toStatus(SaleReconciliationCase record, boolean duplicate) {
        return new CaseStatus(record.getId(), record.getSaleKeyId(), record.getReason(),
            record.getStatus(), duplicate);
    }

    private void requireEnabled() {
        if (!enabled) throw new AccessDeniedException("Reconciliation intake disabled");
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Sale reconciliation access denied");
    }

    public record CaseStatus(UUID caseId, UUID saleReservationId,
            SaleReconciliationCase.Reason reason,
            SaleReconciliationCase.Status status, boolean duplicate) {}
}
