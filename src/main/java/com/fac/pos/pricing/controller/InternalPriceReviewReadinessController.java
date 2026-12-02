package com.fac.pos.pricing.controller;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.pricing.service.InternalPriceReviewReadinessService;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Read-only, default-OFF manager diagnostic. Not a price, approval or
 * publication endpoint; NO request body, policy override or write method.
 */
@RestController
@RequestMapping("/api/v1/internal-price-reviews")
@ConditionalOnProperty(prefix = "fac.pos.pricing",
    name = "internal-review-readiness-enabled", havingValue = "true")
public class InternalPriceReviewReadinessController {
    private final CurrentPosIdentity identity;
    private final InternalPriceReviewReadinessService readiness;

    public InternalPriceReviewReadinessController(CurrentPosIdentity identity,
            InternalPriceReviewReadinessService readiness) {
        this.identity = identity;
        this.readiness = readiness;
    }

    @GetMapping("/{proposalId}/readiness")
    public ResponseEntity<ReadinessView> get(Authentication auth,
            @PathVariable("proposalId") UUID proposalId,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId) {
        String actor = identity.requireIdentityId(auth);
        try {
            var assessment = readiness.assess(actor, merchantId, storeId, proposalId);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ReadinessView(assessment.proposalId(),
                    assessment.status().name(),
                    assessment.snapshotMatchesCurrentDraft(),
                    assessment.blockers().stream().map(Enum::name).toList()));
        } catch (NoSuchElementException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Price review unavailable");
        } catch (IllegalArgumentException invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid review scope");
        }
    }

    public record ReadinessView(UUID proposalId, String status,
            boolean snapshotMatchesCurrentDraft, List<String> blockers) {}
}
