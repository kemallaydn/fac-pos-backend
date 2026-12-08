package com.fac.pos.catalog.controller;

import com.fac.pos.catalog.service.InternalProductCategoryProposalService;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.AssignmentPage;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.CategoryPage;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.CategoryProductPage;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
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
 * Default-OFF, manager-only PROPOSED_UNVERIFIED category history.
 * Never publishes live categories or authorizes price, stock or checkout.
 */
@RestController
@RequestMapping("/api/v1/internal-category-proposals")
@ConditionalOnProperty(prefix = "fac.pos.catalog",
    name = "internal-category-proposal-enabled", havingValue = "true")
public class InternalCategoryProposalReadController {
    private final CurrentPosIdentity identity;
    private final InternalProductCategoryProposalService proposals;

    public InternalCategoryProposalReadController(CurrentPosIdentity identity,
            InternalProductCategoryProposalService proposals) {
        this.identity = identity;
        this.proposals = proposals;
    }

    @GetMapping
    public ResponseEntity<CategoryPage> listCategories(
            Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        validatePage(page, limit);
        String actor = identity.requireIdentityId(authentication);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(proposals.listCategories(actor, merchantId, storeId, page, limit));
    }

    @GetMapping("/products/{productId}")
    public ResponseEntity<AssignmentPage> listAssignments(
            Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @PathVariable("productId") UUID productId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        validatePage(page, limit);
        String actor = identity.requireIdentityId(authentication);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(proposals.listProductCategories(
                actor, merchantId, storeId, productId, page, limit));
    }

    @GetMapping("/{categoryId}/products")
    public ResponseEntity<CategoryProductPage> listProposedCategoryProducts(
            Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @PathVariable("categoryId") UUID categoryId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        validatePage(page, limit);
        String actor = identity.requireIdentityId(authentication);
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(proposals.listProposedCategoryProducts(
                    actor, merchantId, storeId, categoryId, page, limit));
        } catch (NoSuchElementException unavailable) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Category proposal unavailable");
        }
    }

    private static void validatePage(int page, int limit) {
        if (page < 0 || page > 1000 || limit < 1 || limit > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid category proposal page");
        }
    }
}
