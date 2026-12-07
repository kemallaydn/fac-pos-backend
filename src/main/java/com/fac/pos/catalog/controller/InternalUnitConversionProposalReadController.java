package com.fac.pos.catalog.controller;

import com.fac.pos.catalog.entity.InternalUnitConversionCandidate.Status;
import com.fac.pos.catalog.service.InternalUnitConversionCandidateService;
import com.fac.pos.catalog.service.InternalUnitConversionCandidateService.Receipt;
import com.fac.pos.catalog.service.UnverifiedUnitRatio;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Explicit read-only merchant-wide UNVERIFIED rational conversion proposals.
 * No POST, no arithmetic conversion, no approved unit, no stock or price power.
 */
@RestController
@RequestMapping("/api/v1/internal-unit-conversion-proposals")
@ConditionalOnProperty(prefix = "fac.pos.catalog",
    name = "internal-unit-conversion-proposal-enabled", havingValue = "true")
public class InternalUnitConversionProposalReadController {
    private final CurrentPosIdentity identity;
    private final InternalUnitConversionCandidateService candidates;

    public InternalUnitConversionProposalReadController(CurrentPosIdentity identity,
            InternalUnitConversionCandidateService candidates) {
        this.identity = identity;
        this.candidates = candidates;
    }

    @GetMapping
    public ResponseEntity<CandidatePage> list(Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        validatePage(page, limit);
        String actor = identity.requireIdentityId(authentication);
        // The service checks live MANAGE_CATALOG merchant/store authorization
        // BEFORE the merchant-scoped database read.
        var result = candidates.list(actor, merchantId, storeId, page, limit);
        if (!Objects.equals(result.merchantId(), merchantId)
                || !Objects.equals(result.storeId(), storeId)
                || result.page() != page || result.limit() != limit) {
            throw new IllegalStateException("Incompatible conversion proposal scope");
        }
        List<CandidateView> rows = result.candidates().stream()
            .map(receipt -> view(receipt, merchantId)).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(new CandidatePage(merchantId, storeId, page, limit,
                result.hasNext(), List.copyOf(rows)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CandidateView> read(Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @PathVariable("id") UUID id) {
        String actor = identity.requireIdentityId(authentication);
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(view(candidates.read(actor, merchantId, storeId, id), merchantId));
        } catch (NoSuchElementException unavailable) {
            // Do not reveal whether an ID exists under another merchant.
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Unit conversion candidate unavailable");
        }
    }

    private static void validatePage(int page, int limit) {
        if (page < 0 || page > 1000 || limit < 1 || limit > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid unverified unit conversion candidate page");
        }
    }

    private static CandidateView view(Receipt receipt, UUID requestedMerchant) {
        if (receipt == null || !Objects.equals(receipt.merchantId(), requestedMerchant)
                || receipt.status() != Status.PROPOSED_UNVERIFIED
                || receipt.id() == null || receipt.originStoreId() == null
                || receipt.lowerUnitId() == null || receipt.upperUnitId() == null
                || receipt.lowerUnitId().equals(receipt.upperUnitId())) {
            throw new IllegalStateException("Untrusted unit conversion candidate");
        }
        // Verify even malformed persisted data before crossing HTTP boundary.
        // Only exact decimal strings are serialized; JavaScript never guesses a ratio.
        UnverifiedUnitRatio ratio;
        try {
            ratio = new UnverifiedUnitRatio(receipt.numerator(), receipt.denominator());
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("Untrusted unit conversion ratio", invalid);
        }
        return new CandidateView(receipt.id(), receipt.merchantId(),
            receipt.originStoreId(), receipt.lowerUnitId(), receipt.upperUnitId(),
            Long.toString(ratio.numerator()), Long.toString(ratio.denominator()),
            Status.PROPOSED_UNVERIFIED);
    }

    /** Canonical lower/upper UUID order is an index identity, NOT direction authority. */
    public record CandidateView(UUID id, UUID merchantId, UUID originStoreId,
            UUID lowerUnitId, UUID upperUnitId, String numerator,
            String denominator, Status status) {}

    public record CandidatePage(UUID merchantId, UUID storeId, int page, int limit,
            boolean hasNext, List<CandidateView> candidates) {
        public CandidatePage {
            candidates = List.copyOf(candidates);
        }
    }
}
