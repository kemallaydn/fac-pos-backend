package com.fac.pos.catalog.controller;

import com.fac.pos.catalog.entity.InternalCategoryReviewEvent.Decision;
import com.fac.pos.catalog.service.InternalCategoryOwnerReviewService;
import com.fac.pos.catalog.service.InternalCategoryOwnerReviewService.ReviewPage;
import com.fac.pos.catalog.service.InternalCategoryOwnerReviewService.Submission;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Separate default-OFF review-evidence API; NEVER a category publish API. */
@RestController
@RequestMapping("/api/v1/internal-category-proposals/{categoryId}/reviews")
@ConditionalOnProperty(prefix = "fac.pos.catalog",
    name = {"internal-category-proposal-enabled", "internal-category-review-enabled"},
    havingValue = "true")
public class InternalCategoryOwnerReviewController {
    private static final Set<String> FIELDS =
        Set.of("merchantId", "storeId", "requestId", "expectedVersion", "decision");

    private final CurrentPosIdentity identity;
    private final InternalCategoryOwnerReviewService reviews;

    public InternalCategoryOwnerReviewController(CurrentPosIdentity identity,
            InternalCategoryOwnerReviewService reviews) {
        this.identity = identity;
        this.reviews = reviews;
    }

    @PostMapping
    public ResponseEntity<Submission> submit(Authentication authentication,
            @PathVariable("categoryId") UUID categoryId,
            @RequestBody Map<String, Object> body) {
        if (body == null || !body.keySet().equals(FIELDS)) throw invalid();
        try {
            UUID merchantId = UUID.fromString(text(body, "merchantId"));
            UUID storeId = UUID.fromString(text(body, "storeId"));
            UUID requestId = UUID.fromString(text(body, "requestId"));
            String version = text(body, "expectedVersion");
            if (!version.matches("0|[1-9][0-9]{0,11}")) throw invalid();
            long expectedVersion = Long.parseLong(version);
            if (expectedVersion >= 1_000_000_000_000L) throw invalid();
            Decision decision = Decision.valueOf(text(body, "decision"));
            String actor = identity.requireIdentityId(authentication);
            Submission result = reviews.submit(actor, merchantId, storeId,
                categoryId, requestId, expectedVersion, decision);
            return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore()).body(result);
        } catch (IllegalArgumentException invalid) {
            throw invalid();
        } catch (NoSuchElementException unavailable) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Category proposal unavailable");
        } catch (InternalCategoryOwnerReviewService.ReviewConflictException
                 | DataIntegrityViolationException conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Category review request or version conflict");
        }
    }

    @GetMapping
    public ResponseEntity<ReviewPage> list(Authentication authentication,
            @PathVariable("categoryId") UUID categoryId,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        if (page < 0 || page > 1000 || limit < 1 || limit > 50) throw invalid();
        String actor = identity.requireIdentityId(authentication);
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                reviews.list(actor, merchantId, storeId, categoryId, page, limit));
        } catch (NoSuchElementException unavailable) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Category proposal unavailable");
        } catch (IllegalArgumentException badInput) {
            throw invalid();
        }
    }

    /** Read-only authorization/version check, not permission to publish or reserve. */
    @GetMapping("/readiness")
    public ResponseEntity<InternalCategoryOwnerReviewService.ReviewReadiness> readiness(
            Authentication authentication,
            @PathVariable("categoryId") UUID categoryId,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId) {
        String actor = identity.requireIdentityId(authentication);
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                reviews.readiness(actor, merchantId, storeId, categoryId));
        } catch (NoSuchElementException unavailable) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Category proposal unavailable");
        } catch (IllegalArgumentException badInput) {
            throw invalid();
        } catch (InternalCategoryOwnerReviewService.ReviewConflictException conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Category review version unavailable");
        }
    }

    /** Exact original OWNER evidence lookup; never creates or retries a review. */
    @GetMapping("/{requestId}")
    public ResponseEntity<InternalCategoryOwnerReviewService.ReviewReceipt> ownReceipt(
            Authentication authentication,
            @PathVariable("categoryId") UUID categoryId,
            @PathVariable("requestId") UUID requestId,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId) {
        String actor = identity.requireIdentityId(authentication);
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                reviews.getOwnReceipt(actor, merchantId, storeId, categoryId, requestId));
        } catch (NoSuchElementException unavailable) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Category review unavailable");
        } catch (IllegalArgumentException badInput) {
            throw invalid();
        }
    }

    private static String text(Map<String, Object> body, String field) {
        if (!(body.get(field) instanceof String value)) throw invalid();
        return value;
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Invalid internal category review request");
    }
}
