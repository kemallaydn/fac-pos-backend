package com.fac.pos.catalog.controller;

import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.catalog.service.InternalCatalogMasterService.RegisteredProduct;
import com.fac.pos.catalog.service.InternalCatalogMasterService.ListedProducts;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Default-OFF, unpriced INTERNAL product registration; never calls PMS or payment. */
@RestController
@RequestMapping("/api/v1/internal-catalog/products")
@ConditionalOnProperty(prefix = "fac.pos.catalog", name = "internal-master-enabled",
    havingValue = "true")
public class InternalCatalogAdminController {
    private static final Set<String> FIELDS =
        Set.of("merchantId", "storeId", "sku", "description", "barcode");

    private final CurrentPosIdentity identity;
    private final InternalCatalogMasterService products;

    public InternalCatalogAdminController(CurrentPosIdentity identity,
            InternalCatalogMasterService products) {
        this.identity = identity;
        this.products = products;
    }

    @GetMapping
    public ResponseEntity<ListedProducts> list(
            Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "limit", defaultValue = "20") int limit,
            @RequestParam(name = "query", required = false) String query) {
        if (page < 0 || page > 1000 || limit < 1 || limit > 50 ||
                (query != null && (query.length() > 64 ||
                    !query.equals(query.strip()) ||
                    query.chars().anyMatch(Character::isISOControl)))) {
            throw invalid();
        }
        String actor = identity.requireIdentityId(authentication);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(products.listProducts(actor, merchantId, storeId, page, limit, query));
    }

    @PostMapping
    public ResponseEntity<RegisteredProduct> register(
            Authentication authentication, @RequestBody Map<String, Object> body) {
        if (body == null || !body.keySet().equals(FIELDS)) throw invalid();
        try {
            UUID merchant = UUID.fromString(text(body, "merchantId"));
            UUID store = UUID.fromString(text(body, "storeId"));
            String sku = text(body, "sku");
            String description = text(body, "description");
            String barcode = text(body, "barcode");
            // Only the verified principal can supply actor identity.
            String actor = identity.requireIdentityId(authentication);
            RegisteredProduct result = products.register(
                actor, merchant, store, sku, description, barcode);
            return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore()).body(result);
        } catch (IllegalArgumentException invalid) {
            throw invalid();
        } catch (DataIntegrityViolationException duplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Catalog identity already in use");
        }
    }

    private static String text(Map<String, Object> body, String field) {
        Object value = body.get(field);
        if (!(value instanceof String stringValue)) throw invalid();
        return stringValue;
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Invalid internal product identity");
    }
}
