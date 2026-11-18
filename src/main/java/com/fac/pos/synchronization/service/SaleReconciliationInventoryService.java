package com.fac.pos.synchronization.service;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only operator inventory. Even a terminal that was later revoked may
 * leave OPEN cases requiring investigation, without granting payment access.
 */
@Service
public class SaleReconciliationInventoryService {
    private final PosAuthorizationService authorization;
    private final SaleReconciliationCaseRepository cases;
    private final boolean enabled;

    @Autowired
    public SaleReconciliationInventoryService(PosAuthorizationService authorization,
            SaleReconciliationCaseRepository cases,
            @Value("${fac.pos.sales.reconciliation-enabled:false}") boolean enabled) {
        this.authorization = Objects.requireNonNull(authorization);
        this.cases = Objects.requireNonNull(cases);
        this.enabled = enabled;
    }

    @Transactional(readOnly = true)
    public CasePage listOpen(String verifiedIdentityId, UUID merchantId, UUID storeId,
            int page, int size) {
        if (!enabled) throw new AccessDeniedException("Reconciliation inventory disabled");
        if (merchantId == null || storeId == null || page < 0 || page > 1000
                || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid reconciliation inventory page");
        }
        authorization.requireStorePermission(verifiedIdentityId,
            merchantId, storeId, PosPermission.VIEW_REPORTS);

        var sort = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        var result = cases.findByMerchantIdAndStoreIdAndStatus(
            merchantId, storeId, SaleReconciliationCase.Status.OPEN, PageRequest.of(page, size, sort));
        List<CaseItem> entries = result.getContent().stream()
            .map(c -> new CaseItem(c.getId(), c.getSaleKeyId(), c.getReason(),
                c.getStatus(), c.getCreatedAt())).toList();
        return new CasePage(entries, page, result.hasNext());
    }

    public record CasePage(List<CaseItem> entries, int page, boolean hasNext) {}
    public record CaseItem(UUID caseId, UUID saleReservationId,
        SaleReconciliationCase.Reason reason,
        SaleReconciliationCase.Status status,
        Instant openedAt) {}
}
