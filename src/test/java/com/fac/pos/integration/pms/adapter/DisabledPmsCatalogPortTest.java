package com.fac.pos.integration.pms.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fac.pos.catalog.model.CatalogLookupStatus;
import com.fac.pos.catalog.model.PmsLookupRequest;
import org.junit.jupiter.api.Test;

class DisabledPmsCatalogPortTest {
    @Test
    void safeDefaultIsUnknownNotFakeSuccess() {
        var port = new DisabledPmsCatalogPort();
        assertEquals(CatalogLookupStatus.UNKNOWN,
            port.lookup(new PmsLookupRequest("1", "1", 1, "8699118")).status());
    }
}
