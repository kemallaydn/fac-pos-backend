package com.fac.pos.catalog.controller;

import com.fac.pos.catalog.model.CatalogLookupResult;
import com.fac.pos.catalog.service.InternalCatalogMasterService.ListedProducts;
import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Default-OFF, terminal-scoped INTERNAL product identity, not sale authority.
 * Never invokes legacy PMS, publishes money/stock or unlocks checkout.
 */
@RestController
@RequestMapping("/api/v1/internal-catalog/items")
@ConditionalOnProperty(prefix = "fac.pos.catalog", name = "internal-master-enabled",
    havingValue = "true")
public class InternalCatalogIdentityLookupController {
    private final CurrentPosIdentity identity;
    private final InternalCatalogMasterService catalog;

    public InternalCatalogIdentityLookupController(CurrentPosIdentity identity,
            InternalCatalogMasterService catalog) {
        this.identity = identity;
        this.catalog = catalog;
    }

    @GetMapping("/lookup")
    public ResponseEntity<CatalogLookupResult> lookup(
            Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @RequestParam("terminalId") UUID terminalId,
            @RequestParam("barcode") String barcode) {
        if (barcode == null || !barcode.matches("[A-Za-z0-9._-]{1,64}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid internal barcode identity");
        }
        String actor = identity.requireIdentityId(authentication);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(catalog.lookupForAttestedTerminal(
                actor, merchantId, storeId, terminalId, barcode));
    }

    /** Fiyatsız/stoğa yetkisiz, terminal kontrollü INTERNAL metin araması. */
    @GetMapping("/search")
    public ResponseEntity<ListedProducts> search(
            Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @RequestParam("terminalId") UUID terminalId,
            @RequestParam("query") String query,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        if (query == null || query.length() < 2 || query.length() > 64 ||
                !query.equals(query.strip()) ||
                query.chars().anyMatch(Character::isISOControl) ||
                page < 0 || page > 1000 || limit < 1 || limit > 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid internal identity search");
        }
        String actor = identity.requireIdentityId(authentication);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(catalog.searchForAttestedTerminal(
                actor, merchantId, storeId, terminalId, query, page, limit));
    }

}
