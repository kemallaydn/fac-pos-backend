package com.fac.pos.integration.pms.adapter;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Bounded, single-attempt HTTP POST. Never redirects or retries.
 * Only configured HTTPS origin is contacted; barcode never appears in URL.
 */
public final class JdkPmsJsonTransport implements PmsJsonTransport {
    private static final int MAX_RESPONSE_BYTES = 262_144;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);

    private final HttpClient http;
    private final JsonMapper json;

    public JdkPmsJsonTransport(JsonMapper json) {
        this.json = Objects.requireNonNull(json);
        this.http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();
    }

    @Override
    public Map<String, ?> post(URI endpoint, String authorization, Map<String, ?> body)
            throws IOException, InterruptedException {
        byte[] payload;
        try {
            payload = json.writeValueAsBytes(body);
        } catch (JacksonException exception) {
            throw new IOException("PMS request serialization failed", exception);
        }

        var request = HttpRequest.newBuilder(endpoint)
            .timeout(REQUEST_TIMEOUT)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("Authorization", authorization)
            .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
            .build();

        HttpResponse<InputStream> response = http.send(
            request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream data = response.body()) {
            if (response.statusCode() != 200) return null;
            return readBoundedJson(data);
        }
    }

    /** Package-visible so length/type boundaries can be unit tested without network. */
    Map<String, ?> readBoundedJson(InputStream input) throws IOException {
        byte[] data = input.readNBytes(MAX_RESPONSE_BYTES + 1);
        if (data.length > MAX_RESPONSE_BYTES) {
            throw new IOException("PMS response size exceeds safe limit");
        }
        Object parsed;
        try {
            parsed = json.readValue(data, Object.class);
        } catch (JacksonException exception) {
            throw new IOException("PMS response is not valid JSON", exception);
        }
        if (!(parsed instanceof Map<?, ?> source)) return null;
        Map<String, Object> safe = new LinkedHashMap<>();
        for (var entry : source.entrySet()) {
            if (!(entry.getKey() instanceof String key)) return null;
            safe.put(key, entry.getValue());
        }
        return safe;
    }
}
