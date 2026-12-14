package com.fac.pos.inventory.controller;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.inventory.service.InternalStockCountProposalService;
import com.fac.pos.inventory.service.InternalStockCountProposalService.Page;
import com.fac.pos.inventory.service.InternalStockCountProposalService.Comparison;
import com.fac.pos.inventory.service.InternalStockCountProposalService.Receipt;
import java.util.NoSuchElementException;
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
 * Historical PROPOSED_UNVERIFIED observations only. Never represents a live
 * inventory balance, approved measurement or sale/reservation authority.
 */
@RestController
@RequestMapping("/api/v1/internal-stock-count-proposals")
@ConditionalOnProperty(prefix = "fac.pos.inventory",
    name = "stock-count-proposal-enabled", havingValue = "true")
public class InternalStockCountProposalReadController {
    private final CurrentPosIdentity identity;
    private final InternalStockCountProposalService proposals;

    public InternalStockCountProposalReadController(CurrentPosIdentity identity,
            InternalStockCountProposalService proposals) {
        this.identity = identity;
        this.proposals = proposals;
    }

    @GetMapping
    public ResponseEntity<Page> list(
            Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "limit", defaultValue = "20") int limit,
            @RequestParam(name = "productId", required = false) String productId,
            @RequestParam(name = "unitProposalId", required = false) String unitProposalId) {
        validatePage(page, limit);
        // Raw optional values distinguish omitted parameters from explicit blanks.
        // Never silently widen an invalid filter to all store history.
        UUID product = null, unit = null;
        if (productId != null || unitProposalId != null) {
            product = exactFilterId(productId);
            unit = exactFilterId(unitProposalId);
        }
        String actor = identity.requireIdentityId(authentication);
        Page result = product == null
            ? proposals.list(actor, merchantId, storeId, page, limit)
            : proposals.listByDimension(actor, merchantId, storeId, product, unit, page, limit);
        var response = ResponseEntity.ok().cacheControl(CacheControl.noStore());
        // This version marker is emitted only after the scoped filtered query succeeds.
        // It preserves the existing JSON contract, including empty filtered pages.
        if (product != null) {
            response.header("X-POS-Stock-History-Filter", "exact-product-unit-v1");
        }
        return response.body(result);
    }

    private static UUID exactFilterId(String value) {
        try {
            if (value == null || value.length() != 36) throw new IllegalArgumentException();
            UUID id = UUID.fromString(value);
            if (!id.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException();
            return id;
        } catch (IllegalArgumentException invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid stock observation filter pair");
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<Receipt> read(
            Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @PathVariable("id") UUID id) {
        String actor = identity.requireIdentityId(authentication);
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(proposals.read(actor, merchantId, storeId, id));
        } catch (NoSuchElementException unavailable) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Stock count observation unavailable");
        }
    }


    /**
     * Compare two UNVERIFIED historical observations; no stock or sale effect.
     * The authenticated actor is reauthorized before any tenant/store DB read.
     */
    @GetMapping("/compare")
    public ResponseEntity<Comparison> compare(
            Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @RequestParam("fromId") UUID fromId,
            @RequestParam("toId") UUID toId) {
        if (fromId == null || toId == null || fromId.equals(toId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid unverified observation comparison");
        }
        String actor = identity.requireIdentityId(authentication);
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(proposals.compare(actor, merchantId, storeId, fromId, toId));
        } catch (NoSuchElementException unavailable) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Count observations unavailable");
        }
    }

    private static void validatePage(int page, int limit) {
        if (page < 0 || page > 1000 || limit < 1 || limit > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid stock count observation page");
        }
    }
}
