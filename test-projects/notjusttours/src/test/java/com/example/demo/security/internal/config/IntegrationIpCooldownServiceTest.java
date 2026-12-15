package com.example.demo.security.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.demo.shared.web.IntegrationIpCooldown;
import com.example.demo.shared.web.IntegrationIpCooldown.Channel;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.filter.ForwardedHeaderFilter;

class IntegrationIpCooldownServiceTest {

    private final SharedRateLimiter limiter = mock(SharedRateLimiter.class);
    private final PublicRateLimitProperties publicProperties = mock(PublicRateLimitProperties.class);

    private IntegrationIpCooldownService service(boolean enabled) {
        return new IntegrationIpCooldownService(new IntegrationCooldownProperties(
                enabled, "test-only-integration-hash-key-123456", enabled ? 2 : 0),
                publicProperties, limiter);
    }

    private MockHttpServletRequest request() {
        var request = new MockHttpServletRequest("GET", "/1/products/nope");
        request.addHeader("X-Forwarded-For", "192.0.2.1, 10.0.0.1");
        return request;
    }

    @Test
    void disabledAndUnconfiguredIntegrationsDoNotReadOrWriteCounters() throws Exception {
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        for (boolean enabled : new boolean[]{false, true}) {
            service(enabled).filter(Channel.GYG, !enabled).doFilter(
                    request(), new MockHttpServletResponse(), (req, res) -> {
                        calls.incrementAndGet();
                        IntegrationIpCooldown.rejected(
                                (jakarta.servlet.http.HttpServletRequest) req);
                    });
        }
        assertThat(calls.get()).isEqualTo(2);
        verifyNoInteractions(limiter);
    }

    @Test
    void unavailableCounterStoreStopsProcessingWithTheGygErrorContract() throws Exception {
        when(limiter.checkCooldown(anyString(), anyString(), any()))
                .thenThrow(new DataAccessResourceFailureException("test failure"));
        var response = new MockHttpServletResponse();
        var called = new AtomicBoolean();
        service(true).filter(Channel.GYG, true).doFilter(
                request(), response, (req, res) -> called.set(true));
        assertThat(called.get()).isFalse();
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString()).contains("INTERNAL_SYSTEM_FAILURE");
        verify(limiter, never()).startCooldown(anyString(), anyString(), any());
    }

    @Test
    void frameworkForwardingPreservesOurTrustedHopSelection() throws Exception {
        when(limiter.checkCooldown(anyString(), anyString(), any()))
                .thenReturn(new SharedRateLimiter.Decision(false, 300));
        var request = new MockHttpServletRequest("GET", "/1/products/nope");
        request.addHeader("X-Forwarded-For", "203.0.113.99, 192.0.2.101, 10.0.0.1");
        request.addHeader("X-Forwarded-Proto", "https");
        var response = new MockHttpServletResponse();

        new ForwardedHeaderFilter().doFilter(request, response, (forwarded, res) -> {
            var http = (jakarta.servlet.http.HttpServletRequest) forwarded;
            assertThat(http.getHeader("X-Forwarded-For")).isNull();
            assertThat(http.getRemoteAddr()).isEqualTo("203.0.113.99");
            service(true).filter(Channel.GYG, true).doFilter(forwarded, res, (req, out) -> {
                throw new AssertionError("A blocked request must not reach the handler");
            });
        });

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(
                "test-only-integration-hash-key-123456".getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"));
        String expected = HexFormat.of().formatHex(mac.doFinal(
                "integration-ip:v1\n192.0.2.101".getBytes(StandardCharsets.UTF_8)));
        verify(limiter).checkCooldown("gyg", expected, Duration.ofMinutes(5));
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString()).contains("AUTHORIZATION_FAILURE");
        assertThat(response.getHeader("Retry-After")).isEqualTo("300");
    }

    @Test
    void aBusinessErrorDoesNotStartACooldown() throws Exception {
        when(limiter.checkCooldown(anyString(), anyString(), any()))
                .thenReturn(new SharedRateLimiter.Decision(true, 0));
        var response = new MockHttpServletResponse();
        service(true).filter(Channel.GYG, true).doFilter(
                request(), response, (req, res) -> response.setStatus(500));
        assertThat(response.getStatus()).isEqualTo(500);
        verify(limiter, never()).startCooldown(anyString(), anyString(), any());
    }

    @Test
    void persistenceFailurePreservesTheOriginalCredentialRejection() throws Exception {
        when(limiter.checkCooldown(anyString(), anyString(), any()))
                .thenReturn(new SharedRateLimiter.Decision(true, 0));
        when(limiter.startCooldown(anyString(), anyString(), any()))
                .thenThrow(new DataAccessResourceFailureException("test failure"));
        var request = request();
        var response = new MockHttpServletResponse();
        service(true).filter(Channel.GYG, true).doFilter(request, response, (req, res) -> {
            IntegrationIpCooldown.rejected(request);
            response.getWriter().write("{\"errorCode\":\"AUTHORIZATION_FAILURE\"}");
        });
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString()).contains("AUTHORIZATION_FAILURE");
        verify(limiter).startCooldown(eq("gyg"), anyString(), any());
    }
}
