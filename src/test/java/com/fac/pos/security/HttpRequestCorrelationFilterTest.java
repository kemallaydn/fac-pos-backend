package com.fac.pos.security;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class HttpRequestCorrelationFilterTest {
    private final HttpRequestCorrelationFilter filter = new HttpRequestCorrelationFilter();

    @AfterEach void clearRequestMdc() {
        MDC.remove(HttpRequestCorrelationFilter.MDC_KEY);
    }

    private static void validServerUuid(String value) {
        assertNotNull(value);
        assertEquals(36, value.length());
        assertEquals(4, UUID.fromString(value).version());
    }

    @Test void ignoresUntrustedCallerIdButProvidesOwnHeaderAndScopedMdc() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/system/ping");
        request.addHeader(HttpRequestCorrelationFilter.HEADER, "secret-from-untrusted-client");
        var response = new MockHttpServletResponse();
        var inside = new AtomicReference<String>();
        filter.doFilter(request, response, (req, res) -> {
            String id = (String) req.getAttribute(HttpRequestCorrelationFilter.ATTRIBUTE);
            validServerUuid(id);
            assertEquals(id, MDC.get(HttpRequestCorrelationFilter.MDC_KEY));
            assertEquals(id, ((HttpServletResponse) res).getHeader(HttpRequestCorrelationFilter.HEADER));
            inside.set(id);
        });
        assertEquals(inside.get(), response.getHeader(HttpRequestCorrelationFilter.HEADER));
        assertNotEquals("secret-from-untrusted-client", inside.get());
        assertNull(MDC.get(HttpRequestCorrelationFilter.MDC_KEY));
    }

    @Test void deniedResponseKeepsSafeCorrelationButNeverChangesSecurityStatus() throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/auth/me"),
            response, (req, res) -> ((HttpServletResponse) res)
                .setStatus(HttpServletResponse.SC_UNAUTHORIZED));
        assertEquals(HttpServletResponse.SC_UNAUTHORIZED, response.getStatus());
        validServerUuid(response.getHeader(HttpRequestCorrelationFilter.HEADER));
        assertNull(MDC.get(HttpRequestCorrelationFilter.MDC_KEY));
    }

    @Test void restoresPreviousDiagnosticScopeWhenDownstreamThrows() {
        MDC.put(HttpRequestCorrelationFilter.MDC_KEY, "outer-scope");
        var response = new MockHttpServletResponse();
        assertThrows(ServletException.class, () -> filter.doFilter(
            new MockHttpServletRequest("POST", "/api/v1/identity-drafts"),
            response, (req, res) -> {
                assertNotEquals("outer-scope", MDC.get(HttpRequestCorrelationFilter.MDC_KEY));
                throw new ServletException("synthetic-downstream-failure");
            }));
        validServerUuid(response.getHeader(HttpRequestCorrelationFilter.HEADER));
        assertEquals("outer-scope", MDC.get(HttpRequestCorrelationFilter.MDC_KEY));
    }

    @Test void successiveRequestsAreUnlinkableAndMdcIsClearedBetweenThem() throws Exception {
        var first = new MockHttpServletResponse();
        var second = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/system/ping"),
            first, (req, res) -> assertNotNull(MDC.get(HttpRequestCorrelationFilter.MDC_KEY)));
        assertNull(MDC.get(HttpRequestCorrelationFilter.MDC_KEY));
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/system/ping"),
            second, (req, res) -> assertNotNull(MDC.get(HttpRequestCorrelationFilter.MDC_KEY)));
        assertNull(MDC.get(HttpRequestCorrelationFilter.MDC_KEY));
        validServerUuid(first.getHeader(HttpRequestCorrelationFilter.HEADER));
        validServerUuid(second.getHeader(HttpRequestCorrelationFilter.HEADER));
        assertNotEquals(first.getHeader(HttpRequestCorrelationFilter.HEADER),
            second.getHeader(HttpRequestCorrelationFilter.HEADER));
    }
}
