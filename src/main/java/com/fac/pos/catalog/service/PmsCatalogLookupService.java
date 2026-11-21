package com.fac.pos.catalog.service;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.catalog.model.CatalogLookupResult;
import com.fac.pos.catalog.model.PmsLookupRequest;
import com.fac.pos.catalog.port.PmsCatalogPort;
import com.fac.pos.store.entity.StoreStatus;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.repository.TerminalRepository;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * Internal-only catalog lookup; no public HTTP endpoint.
 * Authorization is evaluated BEFORE contacting any external provider.
 * Never uses client-supplied external store/terminal identifiers.
 */
@Service
public class PmsCatalogLookupService {
    private final PosAuthorizationService authorization;
    private final StoreRepository stores;
    private final TerminalRepository terminals;
    private final PmsCatalogPort client;
    private final int providerId;

    public PmsCatalogLookupService(PosAuthorizationService authorization,
            StoreRepository stores, TerminalRepository terminals, PmsCatalogPort client,
            @Value("${fac.pos.pms.provider-id:1}") int providerId) {
        this.authorization = authorization;
        this.stores = stores;
        this.terminals = terminals;
        this.client = client;
        this.providerId = providerId;
    }

    public CatalogLookupResult lookup(String verifiedIdentityId, UUID merchantId,
            UUID storeId, UUID terminalId, String barcode) {
        // Fail closed on malformed barcode/context even when provider is disabled.
        if (barcode == null || !barcode.matches("[A-Za-z0-9._-]{1,64}")) {
            throw new IllegalArgumentException("Invalid barcode");
        }
        authorization.requireActiveTerminalForSale(verifiedIdentityId,
            merchantId, storeId, terminalId);

        var store = stores.findByIdAndMerchantIdAndStatus(
            storeId, merchantId, StoreStatus.ACTIVE)
            .orElseThrow(PmsCatalogLookupService::denied);
        var terminal = terminals.findByIdAndMerchantIdAndStoreIdAndStatus(
            terminalId, merchantId, storeId, TerminalStatus.ACTIVE)
            .orElseThrow(PmsCatalogLookupService::denied);

        CatalogLookupResult result = client.lookup(new PmsLookupRequest(
            store.getCode(), terminal.getCode(), providerId, barcode));
        // Some legacy envelopes claim SUCCESSFUL for an unrelated/synthetic
        // record. Never let a scanned barcode add a DIFFERENT product.
        // This is an identity guard, not price/stock or sale authorization.
        if (result == null || (result.item() != null
                && !barcode.equals(result.item().barcode()))) {
            return CatalogLookupResult.unknown();
        }
        return result;
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("POS access denied");
    }
}
