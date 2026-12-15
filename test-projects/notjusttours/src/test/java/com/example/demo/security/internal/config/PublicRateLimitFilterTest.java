package com.example.demo.security.internal.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class PublicRateLimitFilterTest {

    private static final String HASH = "test-only-public-hashing-secret-123456";
    private static final String PROOF = "test-only-proxy-signing-secret-123456";
    private static final String FRONTEND = "test-frontend-key";
    private static final Duration WINDOW = Duration.ofMinutes(1);
    private SharedRateLimiter limiter;
    private PublicRateLimitFilter filter;

    private static PublicRateLimitProperties properties(boolean enabled) {
        return new PublicRateLimitProperties(enabled, HASH, PROOF, 300, 60, 1200, 60, 3000);
    }

    @BeforeEach
    void setUp() {
        limiter = mock(SharedRateLimiter.class);
        when(limiter.acquire(anyString(), anyString(), anyInt(), any()))
                .thenReturn(new SharedRateLimiter.Decision(true, 0));
        filter = new PublicRateLimitFilter(properties(true),
                new AuthRateLimitProperties(true, 10, WINDOW), limiter, FRONTEND);
    }

    @ParameterizedTest
    @CsvSource({
            "GET,/api/public/places,public.read,300",
            "HEAD,/api/public/reviews,public.read,300",
            "POST,/api/public/transfers/search,public.write,60",
            "PATCH,/api/public/example,public.write,60",
            "GET,/api/media/example,public.media,1200",
            "HEAD,/api/media/videos/example,public.media,1200",
            "POST,/api/auth/guest,public.guest,60",
            "POST,/api/auth/logout,public.write,60",
            "GET,/api/auth/example,public.read,300",
            "POST,/api/auth/register,credential.auth.register,10",
            "POST,/api/auth/login,credential.auth.login,10",
            "POST,/api/auth/verify,credential.auth.verify,10",
            "POST,/api/public/contact,credential.public.contact,10"
    })
    void selectsTheExpectedAllowance(String method, String path, String policy, int requests)
            throws Exception {
        var result = perform(signed(method, path, "192.0.2.10"));
        assertThat(result.chain().getRequest()).isNotNull();
        verify(limiter).acquire(eq(policy), anyString(), eq(requests), eq(WINDOW));
    }

    @ParameterizedTest
    @CsvSource({
            "OPTIONS,/api/public/places",
            "POST,/api/public/payments/stripe/webhook",
            "GET,/api/me",
            "POST,/api/media/uploads",
            "GET,/api/frontend/pages",
            "POST,/internal/cron/rate-limit-cleanup",
            "POST,/gyg/1/book"
    })
    void leavesOtherSecurityPathsToTheirOwnHandlers(String method, String path) throws Exception {
        assertThat(perform(new MockHttpServletRequest(method, path)).chain().getRequest()).isNotNull();
        verifyNoInteractions(limiter);
    }

    @Test
    void neverUsesRawForwardingHeadersOrSocketAddressAsBrowserIdentity() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/public/places");
        request.setRemoteAddr("198.51.100.1");
        request.addHeader("X-Forwarded-For", "192.0.2.10");
        var result = perform(request);
        assertThat(result.response().getStatus()).isEqualTo(403);
        assertThat(result.response().getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(result.chain().getRequest()).isNull();
        verifyNoInteractions(limiter);
    }

    @Test
    void invalidProofCannotFallBackToTheFrontendKey() throws Exception {
        var request = signed("GET", "/api/public/places", "192.0.2.10");
        request.addHeader(ClientAddressProof.IP, "203.0.113.99");
        request.addHeader("X-Frontend-Key", FRONTEND);
        assertThat(perform(request).response().getStatus()).isEqualTo(403);
        verifyNoInteractions(limiter);
    }

    @Test
    void frontendReadsUseASeparateLimitedServiceIdentity() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/public/reviews");
        request.addHeader("X-Frontend-Key", FRONTEND);
        assertThat(perform(request).chain().getRequest()).isNotNull();
        verify(limiter).acquire(eq("public.frontend.read"), anyString(), eq(3000), eq(WINDOW));
    }

    @ParameterizedTest
    @CsvSource({
            "POST,/api/auth/register",
            "POST,/api/auth/guest",
            "POST,/api/public/contact",
            "GET,/api/media/example"
    })
    void frontendKeyAloneCannotSubstituteForBrowserProof(String method, String path)
            throws Exception {
        var request = new MockHttpServletRequest(method, path);
        request.addHeader("X-Frontend-Key", FRONTEND);
        assertThat(perform(request).response().getStatus()).isEqualTo(403);
        verifyNoInteractions(limiter);
    }

    @Test
    void wrongOrDuplicatedFrontendKeysAreRejected() throws Exception {
        var wrong = new MockHttpServletRequest("GET", "/api/public/reviews");
        wrong.addHeader("X-Frontend-Key", "wrong");
        assertThat(perform(wrong).response().getStatus()).isEqualTo(403);
        var duplicate = new MockHttpServletRequest("GET", "/api/public/reviews");
        duplicate.addHeader("X-Frontend-Key", FRONTEND);
        duplicate.addHeader("X-Frontend-Key", FRONTEND);
        assertThat(perform(duplicate).response().getStatus()).isEqualTo(403);
        verifyNoInteractions(limiter);
    }

    @Test
    void changingUntrustedHeadersDoesNotChangeTheCounterButChangingVerifiedIpDoes()
            throws Exception {
        var first = signed("GET", "/api/public/places", "192.0.2.10");
        first.addHeader("X-Forwarded-For", "203.0.113.1");
        perform(first);
        var second = signed("GET", "/api/public/reviews", "192.0.2.10");
        second.addHeader("X-Forwarded-For", "203.0.113.2");
        perform(second);
        perform(signed("GET", "/api/public/places", "192.0.2.11"));
        var hashes = ArgumentCaptor.forClass(String.class);
        verify(limiter, times(3)).acquire(eq("public.read"), hashes.capture(), eq(300), eq(WINDOW));
        assertThat(hashes.getAllValues().get(0)).matches("[0-9a-f]{64}")
                .isEqualTo(hashes.getAllValues().get(1))
                .isNotEqualTo(hashes.getAllValues().get(2));
    }

    @Test
    void exhaustionReturnsRetryAfterAndStopsTheRequest() throws Exception {
        when(limiter.acquire(anyString(), anyString(), anyInt(), any()))
                .thenReturn(new SharedRateLimiter.Decision(false, 23));
        var result = perform(signed("GET", "/api/public/places", "192.0.2.10"));
        assertThat(result.response().getStatus()).isEqualTo(429);
        assertThat(result.response().getHeader("Retry-After")).isEqualTo("23");
        assertThat(result.response().getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(result.chain().getRequest()).isNull();
    }

    @Test
    void databaseFailureReturnsUnavailable() throws Exception {
        when(limiter.acquire(anyString(), anyString(), anyInt(), any()))
                .thenThrow(new DataAccessResourceFailureException("Unavailable"));
        var result = perform(signed("GET", "/api/public/places", "192.0.2.10"));
        assertThat(result.response().getStatus()).isEqualTo(503);
        assertThat(result.response().getHeader("Retry-After")).isEqualTo("1");
        assertThat(result.chain().getRequest()).isNull();
    }

    @Test
    void disabledSharedLimiterPreservesTheLegacyAuthenticationLimiter() throws Exception {
        var auth = new AuthRateLimitProperties(true, 10, WINDOW);
        var request = new MockHttpServletRequest("POST", "/api/auth/register");
        assertThat(new AuthRateLimitFilter(auth, properties(false)).shouldNotFilter(request)).isFalse();
        assertThat(new AuthRateLimitFilter(auth, properties(true)).shouldNotFilter(request)).isTrue();
        filter = new PublicRateLimitFilter(properties(false), auth, limiter, FRONTEND);
        assertThat(perform(request).chain().getRequest()).isNotNull();
        verifyNoInteractions(limiter);
    }

    @Test
    void validatesConfigurationAndRedactsSecrets() {
        assertThatThrownBy(() -> new PublicRateLimitProperties(
                true, "", PROOF, 300, 60, 1200, 60, 3000))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PublicRateLimitProperties(
                true, HASH, PROOF, 0, 60, 1200, 60, 3000))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(properties(true).toString()).doesNotContain(HASH, PROOF);
    }

    private Attempt perform(MockHttpServletRequest request) throws Exception {
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return new Attempt(response, chain);
    }

    private static MockHttpServletRequest signed(String method, String path, String ip)
            throws Exception {
        var request = new MockHttpServletRequest(method, path);
        String time = Long.toString(Instant.now().getEpochSecond());
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(PROOF.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String payload = String.join("\n", "njt-client-ip-v1", time, method, path, ip);
        request.addHeader(ClientAddressProof.IP, ip);
        request.addHeader(ClientAddressProof.TIME, time);
        request.addHeader(ClientAddressProof.SIGNATURE,
                HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8))));
        return request;
    }

    private record Attempt(MockHttpServletResponse response, MockFilterChain chain) {}
}
