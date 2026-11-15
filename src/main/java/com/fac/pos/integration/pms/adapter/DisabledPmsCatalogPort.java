package com.fac.pos.integration.pms.adapter;

import com.fac.pos.catalog.model.CatalogLookupResult;
import com.fac.pos.catalog.model.PmsLookupRequest;
import com.fac.pos.catalog.port.PmsCatalogPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Fail-closed default: no network, no fake successful products. */
@Component
@ConditionalOnProperty(prefix = "fac.pos.pms", name = "enabled",
    havingValue = "false", matchIfMissing = true)
public final class DisabledPmsCatalogPort implements PmsCatalogPort {
    @Override
    public CatalogLookupResult lookup(PmsLookupRequest request) {
        return CatalogLookupResult.unknown();
    }
}
