package com.fac.pos.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * A server-owned, per-request diagnostic identifier, NOT a payment/receipt
 * transaction reference or a trusted client/provider correlation token.
 *
 * Runs before the Spring Security chain so 401/403 responses get a safe ID.
 * It never copies a caller header, URL, credential, body, actor, or receipt ID.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
public final class HttpRequestCorrelationFilter extends OncePerRequestFilter {
    public static final String HEADER = "X-Request-Id";
    public static final String ATTRIBUTE = "com.fac.pos.requestId";
    public static final String MDC_KEY = "pos_request_id";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
            HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String prior = MDC.get(MDC_KEY);
        String requestId = UUID.randomUUID().toString();
        request.setAttribute(ATTRIBUTE, requestId);
        response.setHeader(HEADER, requestId);
        try {
            MDC.put(MDC_KEY, requestId);
            chain.doFilter(request, new CorrelatedResponse(response, requestId));
        } finally {
            // Container threads are reused. An old request ID must never
            // leak into another request or clobber an outer diagnostic scope.
            if (prior == null) {
                MDC.remove(MDC_KEY);
            } else {
                MDC.put(MDC_KEY, prior);
            }
        }
    }

    /**
     * Preserve the diagnostic identifier through ordinary synchronous servlet
     * response resets and header writes. Other response behavior is delegated.
     * This is not a guarantee about container/proxy-generated responses or
     * async dispatch outside the current filter chain.
     */
    private static final class CorrelatedResponse extends HttpServletResponseWrapper {
        private final String requestId;

        private CorrelatedResponse(HttpServletResponse response, String requestId) {
            super(response);
            this.requestId = requestId;
        }

        @Override
        public void reset() {
            super.reset();
            super.setHeader(HEADER, requestId);
        }

        @Override
        public void setHeader(String name, String value) {
            if (!HEADER.equalsIgnoreCase(name)) super.setHeader(name, value);
        }

        @Override
        public void addHeader(String name, String value) {
            if (!HEADER.equalsIgnoreCase(name)) super.addHeader(name, value);
        }

        @Override
        public void setIntHeader(String name, int value) {
            if (!HEADER.equalsIgnoreCase(name)) super.setIntHeader(name, value);
        }

        @Override
        public void addIntHeader(String name, int value) {
            if (!HEADER.equalsIgnoreCase(name)) super.addIntHeader(name, value);
        }

        @Override
        public void setDateHeader(String name, long value) {
            if (!HEADER.equalsIgnoreCase(name)) super.setDateHeader(name, value);
        }

        @Override
        public void addDateHeader(String name, long value) {
            if (!HEADER.equalsIgnoreCase(name)) super.addDateHeader(name, value);
        }
    }
}
