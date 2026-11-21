package com.fac.pos.catalog.controller;

import com.fac.pos.catalog.model.CatalogLookupResult;
import com.fac.pos.catalog.service.PmsCatalogLookupService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only product identity lookup. Provider status UNKNOWN must never be
 * displayed as NOT_FOUND or a free/zero-priced product.
 *
 * All merchant/store/terminal parameters are selectors, NOT proof of authority:
 * the service enforces the verified identity and active, attested sale terminal
 * before any external PMS request. Does not read or accept item prices.
 */
@RestController
@RequestMapping("/api/v1/catalog")
public class CatalogLookupController {
    private final CurrentPosIdentity currentIdentity;
    private final PmsCatalogLookupService catalog;

    public CatalogLookupController(CurrentPosIdentity currentIdentity,
            PmsCatalogLookupService catalog) {
        this.currentIdentity = currentIdentity;
        this.catalog = catalog;
    }

    @GetMapping("/items/lookup")
    public CatalogLookupResult lookup(Authentication authentication,
            @RequestParam UUID merchantId,
            @RequestParam UUID storeId,
            @RequestParam UUID terminalId,
            @RequestParam String barcode) {
        String verifiedIdentityId = currentIdentity.requireIdentityId(authentication);
        return catalog.lookup(verifiedIdentityId, merchantId, storeId, terminalId, barcode);
    }
}
