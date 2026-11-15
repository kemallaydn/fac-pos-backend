package com.fac.pos.integration.pms.adapter;

import java.io.IOException;
import java.net.URI;
import java.util.Map;

/** Injectable transport seam for deterministic contract tests, no real credentials. */
@FunctionalInterface
public interface PmsJsonTransport {
    Map<String, ?> post(URI endpoint, String authorization, Map<String, ?> request)
        throws IOException, InterruptedException;
}
