package com.fac.pos.catalog.controller;

import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.catalog.service.InternalCatalogMasterService.RegisteredProduct;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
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

    @PostMapping
    public ResponseEntity<RegisteredProduct> register(
            Authentication authentication, @RequestBody JsonNode body) {
        if (body == null || !body.isObject() || body.size() != FIELDS.size()) throw invalid();
        var keys = body.fieldNames();
        while (keys.hasNext()) if (!FIELDS.contains(keys.next())) throw invalid();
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

    private static String text(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null || !value.isTextual()) throw invalid();
        return value.textValue();
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Invalid internal product identity");
    }
}
