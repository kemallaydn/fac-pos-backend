package com.fac.pos.synchronization.service;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sales.entity.SaleReservationState;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.entity.SaleReconciliationCase;
import com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;

/**
 * Internal-only proposed dual-control preflight. Identities must come from
 * independently authenticated server sessions, never request-body assertions.
 * This is neither a resolution permit nor verified financial evidence.
 * No bean, public route, provider call, mutation or release.
 */
final class ReconciliationReviewAdmission {
    record Scope(UUID merchantId, UUID storeId, UUID terminalId,
                 UUID clientTransactionId, UUID caseId) {}
    record ReviewContext(Scope scope, UUID saleReservationId, UUID requesterUserId,
                         UUID reviewerUserId, SaleReconciliationCase.Reason reason) {}

    private final PosAuthorizationService authorization;
    private final SaleReconciliationCaseRepository cases;
    private final SaleIdempotencyKeyRepository keys;

    ReconciliationReviewAdmission(PosAuthorizationService authorization,
            SaleReconciliationCaseRepository cases, SaleIdempotencyKeyRepository keys) {
        this.authorization = Objects.requireNonNull(authorization);
        this.cases = Objects.requireNonNull(cases);
        this.keys = Objects.requireNonNull(keys);
    }

    ReviewContext inspect(String verifiedRequester, String verifiedReviewer, Scope scope) {
        if (scope == null || scope.merchantId() == null || scope.storeId() == null
                || scope.terminalId() == null || scope.clientTransactionId() == null
                || scope.caseId() == null || verifiedRequester == null || verifiedRequester.isBlank()
                || verifiedReviewer == null || verifiedReviewer.isBlank()
                || verifiedRequester.equals(verifiedReviewer)) throw denied();
        var requester = authorize(verifiedRequester, scope, false);
        var reviewer = authorize(verifiedReviewer, scope, true);
        if (requester.userId().equals(reviewer.userId())) throw denied();

        var record = cases.findByMerchantIdAndStoreIdAndId(
                scope.merchantId(), scope.storeId(), scope.caseId()).orElseThrow(ReconciliationReviewAdmission::denied);
        if (!scope.caseId().equals(record.getId()) || !scope.merchantId().equals(record.getMerchantId())
                || !scope.storeId().equals(record.getStoreId()) || !scope.terminalId().equals(record.getTerminalId())
                || record.getStatus() != SaleReconciliationCase.Status.OPEN || record.getSaleKeyId() == null
                || record.getReason() == null) throw denied();
        var sale = keys.findById(record.getSaleKeyId()).orElseThrow(ReconciliationReviewAdmission::denied);
        if (!record.getSaleKeyId().equals(sale.getId()) || !scope.merchantId().equals(sale.getMerchantId())
                || !scope.storeId().equals(sale.getStoreId()) || !scope.terminalId().equals(sale.getTerminalId())
                || !scope.clientTransactionId().equals(sale.getClientTransactionId())
                || sale.getState() != SaleReservationState.RESERVED) throw denied();

        // A historical inactive terminal can still be reviewed, not used to sell.
        // Recheck both actors; a future atomic decision must independently revalidate.
        if (!requester.equals(authorize(verifiedRequester, scope, false))
                || !reviewer.equals(authorize(verifiedReviewer, scope, true))) throw denied();
        return new ReviewContext(scope, sale.getId(), requester.userId(), reviewer.userId(), record.getReason());
    }

    private AuthorizedStore authorize(String identity, Scope scope, boolean reviewer) {
        var actor = authorization.requireStorePermission(identity, scope.merchantId(), scope.storeId(), PosPermission.REFUND);
        if (actor == null || actor.userId() == null || !scope.merchantId().equals(actor.merchantId())
                || !scope.storeId().equals(actor.storeId())
                || (reviewer ? actor.role() != MerchantRole.OWNER
                    : actor.role() != MerchantRole.OWNER && actor.role() != MerchantRole.MANAGER)) throw denied();
        var reporting = authorization.requireStorePermission(identity, scope.merchantId(), scope.storeId(), PosPermission.VIEW_REPORTS);
        if (!actor.equals(reporting)) throw denied();
        return actor;
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("Reconciliation review admission denied");
    }
}
