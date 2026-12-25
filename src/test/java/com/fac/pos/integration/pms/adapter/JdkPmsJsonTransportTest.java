package com.fac.pos.integration.pms.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class JdkPmsJsonTransportTest {
    private final JdkPmsJsonTransport transport = new JdkPmsJsonTransport(
        JsonMapper.builder().build());

    @Test
    void parsesJsonBodyWithoutContactingAnyProvider() throws IOException {
        var response = transport.readBoundedJson(
            "{\"responseHeader\":{\"errorCode\":\"SUCCESSFUL\"}}".getBytes(StandardCharsets.UTF_8));
        assertEquals("SUCCESSFUL",
            ((java.util.Map<?, ?>) response.get("responseHeader")).get("errorCode"));
    }

    @Test
    void rejectsOversizePayloadAndMalformedJson() {
        assertThrows(IOException.class, () -> transport.readBoundedJson(
            new byte[262_145]));
        assertThrows(IOException.class, () -> transport.readBoundedJson(
            "{invalid".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void rejectsAmbiguousDuplicateKeysAndTrailingRootsWithoutChangingSharedMapper() throws IOException {
        var shared = JsonMapper.builder()
            .disable(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
        var strict = new JdkPmsJsonTransport(shared);
        for (String invalid : new String[]{
            "{\"responseHeader\":{},\"responseHeader\":{}}",
            "{\"item\":{\"barcode\":\"001\",\"barcode\":\"1\"}}",
            "{\"items\":[{\"description\":\"one\",\"description\":\"two\"}]}",
            "{\"result\":true} {\"result\":false}",
            "{\"result\":true} null"}) {
            assertThrows(IOException.class, () -> strict.readBoundedJson(invalid.getBytes(StandardCharsets.UTF_8)));
        }
        assertEquals(Boolean.TRUE, strict.readBoundedJson("{\"result\":true} \n"
            .getBytes(StandardCharsets.UTF_8)).get("result"));
        var stillLenient = shared.readValue("{\"result\":true,\"result\":false}", Map.class);
        assertEquals(Boolean.FALSE, stillLenient.get("result"));
    }

    @Test
    void rejectsNonObjectBody() throws IOException {
        assertNull(transport.readBoundedJson(
            "[]".getBytes(StandardCharsets.UTF_8)));
    }

    private static HttpServer loopbackServer() throws IOException {
        return HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    private static URI endpoint(HttpServer server) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/getItem");
    }

    @Test
    void receivesCompleteBoundedBodyAndRejectsNonSuccessStatus() throws Exception {
        var server = loopbackServer();
        var requests = new java.util.concurrent.atomic.AtomicInteger();
        server.createContext("/getItem", exchange -> {
            try {
                exchange.getRequestBody().readAllBytes();
                byte[] data = "{\"result\":true}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(requests.incrementAndGet() == 1 ? 200 : 503,
                    data.length);
                exchange.getResponseBody().write(data);
            } finally {
                exchange.close();
            }
        });
        server.start();
        try {
            assertEquals(Boolean.TRUE, transport.post(endpoint(server), "Bearer synthetic",
                Map.of("barcode", "000123")).get("result"));
            assertNull(transport.post(endpoint(server), "Bearer synthetic",
                Map.of("barcode", "000123")));
            assertEquals(2, requests.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void ambiguousSuccessfulHttpBodyFailsClosedWithoutRetry() throws Exception {
        var server = loopbackServer();
        var requests = new java.util.concurrent.atomic.AtomicInteger();
        server.createContext("/getItem", exchange -> {
            try {
                requests.incrementAndGet();
                exchange.getRequestBody().readAllBytes();
                byte[] data = "{\"result\":true,\"result\":false}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, data.length);
                exchange.getResponseBody().write(data);
            } finally {
                exchange.close();
            }
        });
        server.start();
        try {
            assertThrows(IOException.class, () -> transport.post(endpoint(server),
                "Bearer synthetic", Map.of("barcode","001")));
            assertEquals(1,requests.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void chunkedOversizeBodyIsRejectedDuringReceiptWithoutRetry() throws Exception {
        var server = loopbackServer();
        var requests = new java.util.concurrent.atomic.AtomicInteger();
        server.createContext("/getItem", exchange -> {
            try {
                requests.incrementAndGet();
                exchange.getRequestBody().readAllBytes();
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write(new byte[262_145]);
            } catch (IOException cancelled) {
                // The limited subscriber may close the connection before this write finishes.
            } finally {
                exchange.close();
            }
        });
        server.start();
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(8), () -> {
                var error = assertThrows(IOException.class, () ->
                    transport.post(endpoint(server), "Bearer synthetic", Map.of()));
                assertTrue(!(error instanceof HttpTimeoutException),
                    "Oversize should be rejected by the body limit, not the deadline");
            });
            assertEquals(1, requests.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void partialBodyCannotKeepRequestOpenPastDeadline() throws Exception {
        var server = loopbackServer();
        var bodyStarted = new CountDownLatch(1);
        var releaseBody = new CountDownLatch(1);
        var requests = new java.util.concurrent.atomic.AtomicInteger();
        server.createContext("/getItem", exchange -> {
            try {
                requests.incrementAndGet();
                exchange.getRequestBody().readAllBytes();
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write('{');
                exchange.getResponseBody().flush();
                bodyStarted.countDown();
                releaseBody.await(10, TimeUnit.SECONDS);
            } catch (IOException cancelled) {
                // Best-effort cancellation can close the test connection.
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        var shortDeadline = new JdkPmsJsonTransport(JsonMapper.builder().build(),
            Duration.ofSeconds(2));
        server.start();
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(8), () ->
                assertThrows(HttpTimeoutException.class, () ->
                    shortDeadline.post(endpoint(server), "Bearer synthetic", Map.of())));
            assertEquals(0L, bodyStarted.getCount(), "Response headers and partial body sent");
            assertEquals(1, requests.get());
        } finally {
            releaseBody.countDown();
            server.stop(0);
        }
    }
}
