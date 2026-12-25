package com.fac.pos.integration.pms.adapter;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectReader;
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
    private final ObjectReader responseReader;
    private final Duration requestTimeout;

    public JdkPmsJsonTransport(JsonMapper json) {
        this(json, REQUEST_TIMEOUT);
    }

    /** Test seam; production always uses the fixed five-second budget. */
    JdkPmsJsonTransport(JsonMapper json, Duration requestTimeout) {
        this.json = Objects.requireNonNull(json);
        // A provider response is one unambiguous JSON document; do not allow
        // repeated headers/identity fields or silently ignore another root.
        // Keep strictness local: the application mapper/writer is unchanged.
        this.responseReader = this.json.readerFor(Object.class)
            .with(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        this.requestTimeout = Objects.requireNonNull(requestTimeout);
        if (requestTimeout.isZero() || requestTimeout.isNegative()) {
            throw new IllegalArgumentException("Invalid PMS request timeout");
        }
        this.http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();
    }

    @Override
    public Map<String, ?> post(URI endpoint, String authorization, Map<String, ?> body)
            throws IOException, InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("PMS lookup interrupted before send");
        }
        byte[] payload;
        try {
            payload = json.writeValueAsBytes(body);
        } catch (JacksonException exception) {
            throw new IOException("PMS request serialization failed", exception);
        }

        var request = HttpRequest.newBuilder(endpoint)
            .timeout(requestTimeout)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("Authorization", authorization)
            .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
            .build();

        // The byte-array subscriber completes only after the full body. Java 25
        // limiting rejects overflow during receipt and cancels the subscription,
        // rather than allocating an unbounded array or returning a partial body.
        var exchange = http.sendAsync(request, info ->
            HttpResponse.BodySubscribers.limiting(
                HttpResponse.BodySubscribers.ofByteArray(), MAX_RESPONSE_BYTES));
        final HttpResponse<byte[]> response;
        try {
            // Explicit full-response deadline, including a stalled response body.
            response = exchange.get(requestTimeout.toNanos(), TimeUnit.NANOSECONDS);
        } catch (TimeoutException timeout) {
            exchange.cancel(true);
            throw new HttpTimeoutException("PMS response deadline exceeded");
        } catch (InterruptedException interrupted) {
            exchange.cancel(true);
            throw interrupted;
        } catch (ExecutionException failed) {
            if (failed.getCause() instanceof IOException io) throw io;
            throw new IOException("PMS exchange failed", failed.getCause());
        } catch (CancellationException cancelled) {
            throw new IOException("PMS exchange cancelled", cancelled);
        }
        if (response.statusCode() != 200) return null;
        return readBoundedJson(response.body());
    }

    /** Package-visible so length/type boundaries can be unit tested without network. */
    Map<String, ?> readBoundedJson(byte[] data) throws IOException {
        if (data.length > MAX_RESPONSE_BYTES) {
            throw new IOException("PMS response size exceeds safe limit");
        }
        Object parsed;
        try {
            parsed = responseReader.readValue(data);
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
