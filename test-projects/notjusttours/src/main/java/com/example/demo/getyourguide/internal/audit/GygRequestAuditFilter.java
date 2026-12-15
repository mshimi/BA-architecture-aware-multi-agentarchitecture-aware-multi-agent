package com.example.demo.getyourguide.internal.audit;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

/**
 * Capture for the synchronous GYG JSON endpoints. Construct inside each GYG security chain before
 * authentication/cooldown, not as a globally registered servlet filter. Registered only when durable
 * audit delivery is enabled; there is no event-dropping no-op publisher.
 */
public final class GygRequestAuditFilter extends OncePerRequestFilter {
    static final int REQUEST_LIMIT = 16 * 1024;
    private final ChannelEnvironment environment;
    private final String root;
    private final GygRequestAuditEvent.Delivery delivery;
    private final GygAuditSanitizer sanitizer = new GygAuditSanitizer();

    public GygRequestAuditFilter(ChannelEnvironment environment, String root, GygRequestAuditEvent.Delivery delivery) {
        this.environment = java.util.Objects.requireNonNull(environment);
        this.root = java.util.Objects.requireNonNull(root);
        this.delivery = java.util.Objects.requireNonNull(delivery);
    }

    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().substring(request.getContextPath().length()).startsWith(root + "/1/");
    }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        var started = Instant.now();
        long timer = System.nanoTime();
        var id = UUID.randomUUID();
        var input = new CapturedRequest(request);
        var output = new GygAuditResponseCapture(response);
        boolean failed = true;
        try {
            chain.doFilter(input, output);
            failed = false;
        } finally {
            long elapsed = System.nanoTime() - timer;
            try {
                output.finishCapture();
                var requestBytes = input.getContentAsByteArray();
                var requestBody = sanitizer.body(requestBytes, requestBytes.length + (input.overflow ? 1L : 0L),
                        request.getContentType(), requestBytes.length == 0
                                && (request.getContentLengthLong() > 0 || request.getHeader("Transfer-Encoding") != null));
                var responseBody = sanitizer.body(output.bytes(), output.observedBytes(), response.getContentType(), false);
                // GYG endpoints use query parameters on GET only; don't make the servlet parse form bodies.
                var query = "GET".equals(request.getMethod()) ? sanitizer.query(request.getParameterMap()) : Map.<String, String>of();
                var method = request.getMethod();
                if (method.length() > 32) method = "[UNKNOWN]";
                delivery.publish(new GygRequestAuditEvent(1, id, started, environment, method,
                        endpoint(request), query, pathVariables(request), response.getStatus(), sanitizer.errorCode(responseBody),
                        elapsed, failed, requestBody, responseBody));
            } catch (RuntimeException auditFailure) {
                // An audit failure must never turn a successfully created booking into a retryable failure.
                // Delivery step must provide failure metrics/recovery; never log payloads or exception messages.
                LoggerFactory.getLogger(GygRequestAuditFilter.class).error("GYG request audit delivery failed; eventId={}", id);
            }
        }
    }

    private String endpoint(HttpServletRequest request) {
        var path = relativePath(request);
        if (path.matches("/1/(get-availabilities|reserve|book|cancel-booking|cancel-reservation|notify|confirm-booking)/?"))
            return path.replaceAll("/$", "");
        if (path.matches("/1/products/[^/]+/?")) return "/1/products/{productId}";
        if (path.matches("/1/products/[^/]+/(pricing-categories|addons)/?"))
            return "/1/products/{productId}/" + path.substring(path.lastIndexOf('/') + 1);
        if (path.matches("/1/suppliers/[^/]+/products/?")) return "/1/suppliers/{supplierId}/products";
        return "[UNMATCHED]"; // Never persist arbitrary attacker-controlled paths or query strings.
    }

    private Map<String, String> pathVariables(HttpServletRequest request) {
        var path = relativePath(request);
        if (path.matches("/1/products/[^/]+(/(pricing-categories|addons))?"))
            return sanitizer.query(Map.of("productId", new String[]{path.split("/")[3]}));
        if (path.matches("/1/suppliers/[^/]+/products"))
            return sanitizer.query(Map.of("supplierId", new String[]{path.split("/")[3]}));
        return Map.of();
    }

    private String relativePath(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length() + root.length()).replaceAll("/$", "");
    }

    private static final class CapturedRequest extends ContentCachingRequestWrapper {
        private boolean overflow;
        CapturedRequest(HttpServletRequest request) { super(request, REQUEST_LIMIT); }
        @Override protected void handleContentOverflow(int limit) { overflow = true; }
    }
}
