package com.fac.pos.integration.pms.adapter;

import com.fac.pos.catalog.adapter.LegacyPmsCatalogMapper;
import com.fac.pos.catalog.model.CatalogLookupResult;
import com.fac.pos.catalog.model.PmsLookupRequest;
import com.fac.pos.catalog.port.PmsCatalogPort;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.util.Objects;

/**
 * Server-configured HTTPS-only PMS getItem adapter; no automatic retry.
 * Provider credentials are never returned, logged, or copied from legacy source.
 */
public final class LegacyHttpPmsCatalogPort implements PmsCatalogPort {
    private final URI endpoint;
    private final String authorization;
    private final PmsJsonTransport transport;
    private final PmsReadOnlyRequestGate admission;
    private final LegacyPmsCatalogMapper mapper = new LegacyPmsCatalogMapper();

    public LegacyHttpPmsCatalogPort(String baseUrl, String authorization, PmsJsonTransport transport) {
        this(baseUrl, authorization, transport, new PmsReadOnlyRequestGate());
    }

    /** Package-visible gate seam for deterministic source admission tests. */
    LegacyHttpPmsCatalogPort(String baseUrl, String authorization, PmsJsonTransport transport,
            PmsReadOnlyRequestGate admission) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("PMS base URL is required");
        }
        URI base = URI.create(baseUrl);
        if (!"https".equalsIgnoreCase(base.getScheme()) || base.getHost() == null
                || base.getRawUserInfo() != null || base.getRawQuery() != null
                || base.getRawFragment() != null) {
            throw new IllegalArgumentException("PMS base URL must be an HTTPS URL without credentials/query");
        }
        String path = base.toString().endsWith("/") ? base.toString() : base + "/";
        this.endpoint = URI.create(path).resolve("getItem");
        if (!Objects.equals(base.getHost(), endpoint.getHost())) {
            throw new IllegalArgumentException("Invalid PMS endpoint host");
        }
        if (authorization == null || authorization.isBlank()
                || authorization.contains("\r") || authorization.contains("\n")
                || !(authorization.startsWith("Basic ") || authorization.startsWith("Bearer "))) {
            throw new IllegalArgumentException("PMS Authorization credential must be configured securely");
        }
        this.authorization = authorization;
        this.transport = Objects.requireNonNull(transport);
        this.admission = Objects.requireNonNull(admission);
    }

    @Override
    public CatalogLookupResult lookup(PmsLookupRequest request) {
        Objects.requireNonNull(request);
        // Literal "null" sentinels and empty cashierCode are observed in legacy
        // NetworkProxy.getItem; no signing secrets are embedded in this source.
        var header = Map.of(
            "storeNo", request.storeNo(),
            "posNo", request.posNo(),
            "cashierCode", "",
            "securityInfo", Map.of("userId", "null", "password", "null"),
            "providerId", request.providerId()
        );
        var body = Map.of("requestHeader", header, "barcode", request.barcode());
        // Gate only the approved read-only identity lookup, not PSP/TMS or
        // financial POST. Always release the in-flight permit (even on error).
        // A saturated source is UNKNOWN, never proof of a missing product.
        try (var permit = admission.tryAcquire()) {
            if (permit == null) return CatalogLookupResult.unknown();
            return mapper.map(transport.post(endpoint, authorization, body));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return CatalogLookupResult.unknown();
        } catch (IOException ex) {
            // Timeouts, malformed responses and transport errors do NOT imply NOT_FOUND.
            return CatalogLookupResult.unknown();
        }
    }
}
