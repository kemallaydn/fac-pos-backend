package com.fac.pos.catalog.controller;

import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.catalog.service.InternalCatalogMasterService.AdminProduct;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Optional backend-managed identity metadata only. Never edits SKU/barcodes,
 * supplies price/stock, invokes external PMS or grants checkout authority.
 */
@RestController
@RequestMapping("/api/v1/internal-catalog/products")
@ConditionalOnProperty(prefix = "fac.pos.catalog", name = "internal-master-enabled",
    havingValue = "true")
public class InternalCatalogMutationController {
    private static final Set<String> RENAME_FIELDS =
        Set.of("merchantId", "storeId", "expectedVersion", "description");
    private static final Set<String> DISABLE_FIELDS =
        Set.of("merchantId", "storeId", "expectedVersion");
    private final CurrentPosIdentity identity;
    private final InternalCatalogMasterService catalog;

    public InternalCatalogMutationController(CurrentPosIdentity identity,
            InternalCatalogMasterService catalog) {
        this.identity = identity;
        this.catalog = catalog;
    }

    /** Versioned detail; current identity only, no unpriced-list DTO changes. */
    @GetMapping("/{productId}")
    public ResponseEntity<AdminProduct> get(
            Authentication authentication,
            @PathVariable("productId") UUID productId,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId) {
        String actor = identity.requireIdentityId(authentication);
        return respond(() -> catalog.readAdminProduct(
            actor, merchantId, storeId, productId));
    }

    /** Exact metadata edit, no blind writer and no actor/sku/barcode field. */
    @PatchMapping("/{productId}")
    public ResponseEntity<AdminProduct> rename(
            Authentication authentication, @PathVariable("productId") UUID productId,
            @RequestBody Map<String, Object> body) {
        requireFields(body, RENAME_FIELDS);
        UUID merchantId = uuid(body, "merchantId");
        UUID storeId = uuid(body, "storeId");
        long expected = expectedVersion(body);
        String description = text(body, "description");
        String actor = identity.requireIdentityId(authentication);
        return respond(() -> catalog.renameDescription(actor,
            merchantId, storeId, productId, expected, description));
    }

    /** Intentional soft-disable. No retry if request outcome is unknown. */
    @PostMapping("/{productId}/disable")
    public ResponseEntity<AdminProduct> disable(
            Authentication authentication, @PathVariable("productId") UUID productId,
            @RequestBody Map<String, Object> body) {
        requireFields(body, DISABLE_FIELDS);
        UUID merchantId = uuid(body, "merchantId");
        UUID storeId = uuid(body, "storeId");
        long expected = expectedVersion(body);
        String actor = identity.requireIdentityId(authentication);
        return respond(() -> catalog.disableProduct(actor,
            merchantId, storeId, productId, expected));
    }

    private static ResponseEntity<AdminProduct> respond(Supplier<AdminProduct> action) {
        try {
            return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore()).body(action.get());
        } catch (NoSuchElementException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Internal product unavailable");
        } catch (OptimisticLockingFailureException stale) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Internal product version conflict");
        } catch (IllegalArgumentException malformed) {
            throw invalid();
        }
    }

    private static void requireFields(Map<String, Object> body, Set<String> expected) {
        if (body == null || !body.keySet().equals(expected)) throw invalid();
    }

    private static UUID uuid(Map<String, Object> body, String key) {
        String raw = text(body, key);
        try {
            var parsed = UUID.fromString(raw);
            if (!parsed.toString().equalsIgnoreCase(raw)) throw invalid();
            return parsed;
        } catch (IllegalArgumentException malformed) {
            throw invalid();
        }
    }

    private static String text(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (!(value instanceof String stringValue)) throw invalid();
        return stringValue;
    }

    private static long expectedVersion(Map<String, Object> body) {
        Object raw = body.get("expectedVersion");
        if (!(raw instanceof Integer || raw instanceof Long)) throw invalid();
        long version = ((Number) raw).longValue();
        if (version < 0) throw invalid();
        return version;
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Invalid internal product mutation request");
    }
}
