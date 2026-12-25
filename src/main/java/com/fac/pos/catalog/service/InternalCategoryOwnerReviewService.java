package com.fac.pos.catalog.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.authorization.service.RolePermissionPolicy;
import com.fac.pos.catalog.entity.InternalCategoryProposal;
import com.fac.pos.catalog.entity.InternalCategoryReviewEvent;
import com.fac.pos.catalog.entity.InternalCategoryReviewEvent.Decision;
import com.fac.pos.catalog.repository.InternalCategoryProposalRepository;
import com.fac.pos.catalog.repository.InternalCategoryReviewEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.HashSet;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Only independent OWNER category review EVIDENCE; no approval or publication.
 * Business/issuer/price/unit/tax/stock/checkout gates remain separately blocked.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.catalog",
    name = {"internal-category-proposal-enabled", "internal-category-review-enabled"},
    havingValue = "true")
public class InternalCategoryOwnerReviewService {
    private static final String STATUS = "REVIEW_ONLY_UNVERIFIED";
    private final PosAuthorizationService authorization;
    private final InternalCategoryProposalRepository categories;
    private final InternalCategoryReviewEventRepository events;
    private final PosAuditService audit;
    private final Clock clock;

    public InternalCategoryOwnerReviewService(PosAuthorizationService authorization,
            InternalCategoryProposalRepository categories,
            InternalCategoryReviewEventRepository events, PosAuditService audit) {
        this.authorization = authorization;
        this.categories = categories;
        this.events = events;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /**
     * The caller supplies a stable UUID idempotency key and previous version.
     * Replaying the identical request returns the recorded receipt but creates
     * no second event or audit. A conflicting request/version is HTTP 409.
     */
    @Transactional
    public Submission submit(String verifiedActor, UUID merchantId, UUID storeId,
            UUID categoryId, UUID requestId, long expectedVersion, Decision decision) {
        validateIdentity(merchantId, storeId, categoryId);
        if (requestId == null || decision == null || expectedVersion < 0
                || expectedVersion >= 1_000_000_000_000L) {
            throw new IllegalArgumentException("Invalid unverified category review");
        }
        var actor = requireIndependentOwner(verifiedActor, merchantId, storeId, categoryId);

        var replay = events.findByRequestIdAndMerchantId(requestId, merchantId);
        if (replay.isPresent()) {
            var previous = replay.orElseThrow();
            if (!requestId.equals(previous.getRequestId()) || !merchantId.equals(previous.getMerchantId())
                    || !storeId.equals(previous.getStoreId())
                    || !categoryId.equals(previous.getCategoryId())
                    || !actor.userId().equals(previous.getReviewerId())
                    || previous.getVersion() != expectedVersion + 1
                    || previous.getDecision() != decision) {
                throw new ReviewConflictException();
            }
            return new Submission(receipt(previous, merchantId, categoryId), true);
        }
        long current = events.findTopByMerchantIdAndCategoryIdOrderByVersionDesc(
            merchantId, categoryId).map(entry -> {
                receipt(entry, merchantId, categoryId);
                return entry.getVersion();
            }).orElse(0L);
        if (current != expectedVersion) {
            throw new ReviewConflictException();
        }
        var recorded = events.saveAndFlush(new InternalCategoryReviewEvent(
            requestId, merchantId, storeId, categoryId, actor.userId(),
            expectedVersion + 1, decision, clock.instant()));
        var saved = receipt(recorded, merchantId, categoryId);
        if (!requestId.equals(saved.requestId()) || !storeId.equals(saved.storeId())
                || !actor.userId().equals(recorded.getReviewerId())
                || recorded.getVersion() != expectedVersion + 1 || decision != recorded.getDecision()) {
            throw new IllegalStateException("Inconsistent category review evidence");
        }
        audit.record(merchantId, storeId, null, actor.userId(),
            "INTERNAL_CATEGORY_REVIEW_RECORDED", requestId, null);
        return new Submission(saved, false);
    }

    /**
     * Exact original OWNER receipt recovery. An absent receipt is not proof
     * that an uncertain submission failed and cannot authorize a new request.
     */
    @Transactional(readOnly = true)
    public ReviewReceipt getOwnReceipt(String verifiedActor, UUID merchantId, UUID storeId,
            UUID categoryId, UUID requestId) {
        validateIdentity(merchantId, storeId, categoryId);
        if (requestId == null) throw new IllegalArgumentException("Invalid review request");
        var actor = requireIndependentOwner(verifiedActor, merchantId, storeId, categoryId);
        var recorded = events.findByRequestIdAndMerchantIdAndStoreIdAndCategoryIdAndReviewerId(
            requestId, merchantId, storeId, categoryId, actor.userId())
            .orElseThrow(() -> new NoSuchElementException("Category review unavailable"));
        if (!requestId.equals(recorded.getRequestId())
                || !merchantId.equals(recorded.getMerchantId())
                || !storeId.equals(recorded.getStoreId())
                || !categoryId.equals(recorded.getCategoryId())
                || !actor.userId().equals(recorded.getReviewerId())) {
            throw new IllegalStateException("Inconsistent category review evidence");
        }
        return receipt(recorded, merchantId, categoryId);
    }

    /**
     * Read-only preflight before a client persists a new review intent.
     * The POST must independently recheck scope, reviewer and version;
     * this observation is never a reservation or approval.
     */
    @Transactional(readOnly = true)
    public ReviewReadiness readiness(String verifiedActor, UUID merchantId, UUID storeId,
            UUID categoryId) {
        validateIdentity(merchantId, storeId, categoryId);
        requireIndependentOwner(verifiedActor, merchantId, storeId, categoryId);
        long version = events.findTopByMerchantIdAndCategoryIdOrderByVersionDesc(
            merchantId, categoryId)
            .map(entry -> {
                receipt(entry, merchantId, categoryId);
                return entry.getVersion();
            }).orElse(0L);
        if (version >= 1_000_000_000_000L) throw new ReviewConflictException();
        return new ReviewReadiness(merchantId, storeId, categoryId,
            Long.toString(version), STATUS);
    }

    private PosAuthorizationService.AuthorizedStore requireIndependentOwner(
            String verifiedActor, UUID merchantId, UUID storeId, UUID categoryId) {
        var actor = requireScope(verifiedActor, merchantId, storeId);
        if (actor.role() != MerchantRole.OWNER) {
            throw new AccessDeniedException("Category review requires OWNER");
        }
        var proposal = category(merchantId, categoryId);
        if (actor.userId().equals(proposal.getProposedBy())) {
            throw new AccessDeniedException("Independent category review required");
        }
        return actor;
    }

    /** History is internal-only. A MANAGER can read, but cannot record a review. */
    @Transactional(readOnly = true)
    public ReviewPage list(String verifiedActor, UUID merchantId, UUID storeId,
            UUID categoryId, int page, int limit) {
        validateIdentity(merchantId, storeId, categoryId);
        if (page < 0 || page > 1000 || limit < 1 || limit > 50) {
            throw new IllegalArgumentException("Invalid category review page");
        }
        requireScope(verifiedActor, merchantId, storeId);
        category(merchantId, categoryId);
        var slice = events.findByMerchantIdAndCategoryId(merchantId, categoryId,
            PageRequest.of(page, limit, Sort.by(Sort.Direction.DESC, "version")));
        var rows = slice.getContent();
        if (rows.size() > limit || (slice.hasNext() && rows.size() != limit)) {
            throw new IllegalStateException("Inconsistent category review page");
        }
        var requests = new HashSet<UUID>();
        var reviews = new java.util.ArrayList<ReviewReceipt>();
        long previous = Long.MAX_VALUE;
        for (var entry : rows) {
            var value = receipt(entry, merchantId, categoryId);
            if (!requests.add(value.requestId()) || entry.getVersion() >= previous) {
                throw new IllegalStateException("Inconsistent category review history");
            }
            previous = entry.getVersion();
            reviews.add(value);
        }
        return new ReviewPage(merchantId, storeId, categoryId,
            InternalCategoryProposal.Status.PROPOSED_UNVERIFIED,
            page, limit, page < 1000 && slice.hasNext(), List.copyOf(reviews));
    }

    private PosAuthorizationService.AuthorizedStore requireScope(String actor, UUID merchantId, UUID storeId) {
        var scope = authorization.requireStorePermission(actor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (scope == null || scope.userId() == null || !merchantId.equals(scope.merchantId())
                || !storeId.equals(scope.storeId())
                || !RolePermissionPolicy.allows(scope.role(), PosPermission.MANAGE_CATALOG)) {
            throw new AccessDeniedException("POS access denied");
        }
        return scope;
    }

    private InternalCategoryProposal category(UUID merchantId, UUID categoryId) {
        var value = categories.findByIdAndMerchantIdAndStatus(
            categoryId, merchantId, InternalCategoryProposal.Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Category proposal unavailable"));
        if (!merchantId.equals(value.getMerchantId()) || !categoryId.equals(value.getId())
                || value.getProposedBy() == null
                || value.getStatus() != InternalCategoryProposal.Status.PROPOSED_UNVERIFIED) {
            throw new IllegalStateException("Corrupt unverified category proposal");
        }
        return value;
    }

    private static void validateIdentity(UUID merchantId, UUID storeId, UUID categoryId) {
        if (merchantId == null || storeId == null || categoryId == null) {
            throw new IllegalArgumentException("Invalid category review scope");
        }
    }

    private static ReviewReceipt receipt(InternalCategoryReviewEvent value,
            UUID merchantId, UUID categoryId) {
        if (value == null || !merchantId.equals(value.getMerchantId())
                || !categoryId.equals(value.getCategoryId()) || value.getRequestId() == null
                || value.getStoreId() == null || value.getReviewerId() == null
                || value.getDecision() == null || value.getRecordedAt() == null
                || value.getVersion() < 1 || value.getVersion() > 1_000_000_000_000L) {
            throw new IllegalStateException("Inconsistent category review evidence");
        }
        return new ReviewReceipt(value.getRequestId(), value.getMerchantId(),
            value.getStoreId(), value.getCategoryId(), Long.toString(value.getVersion()),
            value.getDecision(), STATUS, value.getRecordedAt());
    }

    public record ReviewReceipt(UUID requestId, UUID merchantId, UUID storeId,
        UUID categoryId, String version, Decision decision,
        String status, Instant recordedAt) {}
    public record Submission(ReviewReceipt review, boolean replayed) {}
    public record ReviewReadiness(UUID merchantId, UUID storeId, UUID categoryId,
            String expectedVersion, String status) {}
    public record ReviewPage(UUID merchantId, UUID storeId, UUID categoryId,
        InternalCategoryProposal.Status categoryStatus, int page, int limit,
        boolean hasNext, List<ReviewReceipt> reviews) {}
    public static class ReviewConflictException extends RuntimeException {
        public ReviewConflictException() {
            super("Category review version or request conflict");
        }
    }
}
