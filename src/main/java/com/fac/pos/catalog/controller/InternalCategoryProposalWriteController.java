package com.fac.pos.catalog.controller;

import com.fac.pos.catalog.service.InternalProductCategoryProposalService;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.AssignmentReceipt;
import com.fac.pos.catalog.service.InternalProductCategoryProposalService.CategoryReceipt;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Explicit administrative submissions, never approval of taxonomy for sale.
 * The merchant/store MANAGE_CATALOG authorization and audit stay in the service.
 * Feature is default OFF and has no connection to price, stock or checkout.
 */
@RestController
@RequestMapping("/api/v1/internal-category-proposals")
@ConditionalOnProperty(prefix = "fac.pos.catalog",
    name = "internal-category-proposal-enabled", havingValue = "true")
public class InternalCategoryProposalWriteController {
    private static final Set<String> CATEGORY_FIELDS =
        Set.of("merchantId", "storeId", "code", "displayName");
    private static final Set<String> ASSIGNMENT_FIELDS =
        Set.of("merchantId", "storeId", "categoryId");

    private final CurrentPosIdentity identity;
    private final InternalProductCategoryProposalService proposals;

    public InternalCategoryProposalWriteController(CurrentPosIdentity identity,
            InternalProductCategoryProposalService proposals) {
        this.identity = identity;
        this.proposals = proposals;
    }

    @PostMapping
    public ResponseEntity<CategoryReceipt> proposeCategory(
            Authentication authentication, @RequestBody Map<String, Object> body) {
        if (body == null || !body.keySet().equals(CATEGORY_FIELDS)) throw invalid();
        try {
            UUID merchantId = UUID.fromString(text(body, "merchantId"));
            UUID storeId = UUID.fromString(text(body, "storeId"));
            String code = text(body, "code");
            String displayName = text(body, "displayName");
            String actor = identity.requireIdentityId(authentication);
            CategoryReceipt result = proposals.proposeCategory(
                actor, merchantId, storeId, code, displayName);
            return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore()).body(result);
        } catch (IllegalArgumentException badInput) {
            throw invalid();
        } catch (DataIntegrityViolationException duplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Category proposal already exists");
        }
    }

    @PostMapping("/products/{productId}")
    public ResponseEntity<AssignmentReceipt> proposeProductCategory(
            Authentication authentication, @PathVariable("productId") UUID productId,
            @RequestBody Map<String, Object> body) {
        if (productId == null || body == null ||
                !body.keySet().equals(ASSIGNMENT_FIELDS)) throw invalid();
        try {
            UUID merchantId = UUID.fromString(text(body, "merchantId"));
            UUID storeId = UUID.fromString(text(body, "storeId"));
            UUID categoryId = UUID.fromString(text(body, "categoryId"));
            String actor = identity.requireIdentityId(authentication);
            AssignmentReceipt result = proposals.proposeProductCategory(
                actor, merchantId, storeId, productId, categoryId);
            return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore()).body(result);
        } catch (IllegalArgumentException badInput) {
            throw invalid();
        } catch (NoSuchElementException unavailable) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Product or category proposal unavailable");
        } catch (DataIntegrityViolationException duplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Product category proposal already exists");
        }
    }

    private static String text(Map<String, Object> body, String field) {
        if (!(body.get(field) instanceof String value)) throw invalid();
        return value;
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Invalid unverified category proposal");
    }
}
