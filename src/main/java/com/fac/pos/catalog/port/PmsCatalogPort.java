package com.fac.pos.catalog.port;

import com.fac.pos.catalog.model.CatalogLookupResult;
import com.fac.pos.catalog.model.PmsLookupRequest;

/** The only boundary allowed to query external PMS for catalog metadata. */
public interface PmsCatalogPort {
    CatalogLookupResult lookup(PmsLookupRequest request);
}
