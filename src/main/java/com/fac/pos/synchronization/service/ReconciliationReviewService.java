package com.fac.pos.synchronization.service;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Independently gated metadata-only store review; never calls providers or modifies cases. */
@Service
public class ReconciliationReviewService {
    private final PosAuthorizationService authorization;
    private final SaleReconciliationCaseRepository cases;
    private final boolean enabled;

    public ReconciliationReviewService(PosAuthorizationService authorization,
            SaleReconciliationCaseRepository cases,
            @Value("${fac.pos.sales.reconciliation-review-enabled:false}") boolean enabled) {
        this.authorization = authorization;
        this.cases = cases;
        this.enabled = enabled;
    }

    @Transactional(readOnly = true)
    public Page list(String identity, UUID merchant, UUID store, int page, int limit) {
        if (!enabled) throw new AccessDeniedException("Reconciliation review disabled");
        if (merchant == null || store == null || page < 0 || page > 1000 || limit < 1 || limit > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid reconciliation review page");
        }
        authorization.requireStorePermission(identity, merchant, store, PosPermission.VIEW_REPORTS);
        var rows = cases.findByMerchantIdAndStoreIdAndStatus(merchant, store,
            SaleReconciliationCase.Status.OPEN, PageRequest.of(page, limit,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        var entries = rows.getContent().stream().map(row -> {
            if (!merchant.equals(row.getMerchantId()) || !store.equals(row.getStoreId())
                    || row.getStatus() != SaleReconciliationCase.Status.OPEN) {
                throw new IllegalStateException("Invalid scoped review row");
            }
            return new Entry(row.getId(), row.getReason(), row.getStatus(), row.getCreatedAt());
        }).toList();
        return new Page(merchant, store, page, page < 1000 && rows.hasNext(), entries);
    }

    public record Page(UUID merchantId, UUID storeId, int page, boolean hasNext, List<Entry> entries) {
        public Page { entries = List.copyOf(entries); }
    }
    public record Entry(UUID caseId, SaleReconciliationCase.Reason reason,
        SaleReconciliationCase.Status status, Instant openedAt) {}
}
