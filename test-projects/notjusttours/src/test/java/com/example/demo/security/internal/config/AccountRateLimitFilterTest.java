package com.example.demo.security.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class AccountRateLimitFilterTest {

    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final String HASH_KEY = "test-only-account-hashing-secret-123456";
    private SharedRateLimiter limiter;
    private AccountRateLimitFilter filter;

    @BeforeEach
    void setUp() {
        limiter = mock(SharedRateLimiter.class);
        when(limiter.acquire(anyString(), anyString(), anyInt(), any()))
                .thenReturn(new SharedRateLimiter.Decision(true, 0));
        filter = new AccountRateLimitFilter(properties(true, HASH_KEY), limiter);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @CsvSource({
            "CUSTOMER,GET,/api/me,customer.read,300",
            "CUSTOMER,HEAD,/api/customer/profile,customer.read,300",
            "CUSTOMER,PUT,/api/customer/profile,customer.write,60",
            "CUSTOMER,POST,/api/cart/items,customer.write,60",
            "CUSTOMER,GET,/api/orders/example,customer.read,300",
            "GUEST,GET,/api/cart/items,guest.read,300",
            "GUEST,POST,/api/cart/items,guest.write,60",
            "ADMIN,GET,/api/admin/customers,admin.read,600",
            "ADMIN,POST,/api/admin/customers,admin.write,120",
            "SUPPLIER,GET,/api/supplier/bookings,supplier.read,600",
            "SUPPLIER,PATCH,/api/supplier/bookings/example,supplier.write,120",
            "CUSTOMER,GET,/api/media/videos/example,account.media,1200",
            "CUSTOMER,GET,/api/notifications/stream,account.stream,30",
            "ADMIN,GET,/api/admin/notifications/stream,account.stream,30",
            "CUSTOMER,POST,/api/account/change-password,account.credentials,10",
            "CUSTOMER,POST,/api/account/change-email,account.credentials,10",
            "CUSTOMER,DELETE,/api/account/credentials/google,account.credentials,10"
    })
    void appliesTheExpectedAllowance(String role, String method, String path,
            String policy, int allowance) throws Exception {
        authenticate("account-one", role);
        var attempt = request(method, path, "192.0.2.1");
        assertThat(attempt.chain().getRequest()).isNotNull();
        verify(limiter).acquire(eq(policy), anyString(), eq(allowance), eq(WINDOW));
    }

    @Test
    void changingIpOrSessionDoesNotChangeTheAccountKey() throws Exception {
        authenticate("account-one", "CUSTOMER");
        request("GET", "/api/me", "192.0.2.1");
        authenticate("account-one", "CUSTOMER");
        request("GET", "/api/customer/profile", "198.51.100.1");
        var hashes = ArgumentCaptor.forClass(String.class);
        verify(limiter, times(2)).acquire(eq("customer.read"), hashes.capture(), eq(300), eq(WINDOW));
        assertThat(hashes.getAllValues().getFirst()).matches("[0-9a-f]{64}");
        assertThat(hashes.getAllValues().getFirst()).isEqualTo(hashes.getAllValues().getLast());
    }

    @Test
    void accountsSharingAnIpHaveIndependentKeys() throws Exception {
        authenticate("account-one", "CUSTOMER");
        request("GET", "/api/me", "192.0.2.1");
        authenticate("account-two", "CUSTOMER");
        request("GET", "/api/me", "192.0.2.1");
        var hashes = ArgumentCaptor.forClass(String.class);
        verify(limiter, times(2)).acquire(eq("customer.read"), hashes.capture(), eq(300), eq(WINDOW));
        assertThat(hashes.getAllValues().getFirst()).isNotEqualTo(hashes.getAllValues().getLast());
    }

    @Test
    void denialStopsTheRequestAndIncludesRetryAfter() throws Exception {
        authenticate("account-one", "CUSTOMER");
        when(limiter.acquire(anyString(), anyString(), anyInt(), any()))
                .thenReturn(new SharedRateLimiter.Decision(false, 23));
        var attempt = request("GET", "/api/me", "192.0.2.1");
        assertThat(attempt.chain().getRequest()).isNull();
        assertThat(attempt.response().getStatus()).isEqualTo(429);
        assertThat(attempt.response().getHeader("Retry-After")).isEqualTo("23");
        assertThat(attempt.response().getContentAsString()).contains("\"code\":\"RATE_LIMITED\"");
    }

    @Test
    void storeFailureIsUnavailableRatherThanQuotaExhaustion() throws Exception {
        authenticate("account-one", "CUSTOMER");
        when(limiter.acquire(anyString(), anyString(), anyInt(), any()))
                .thenThrow(new DataAccessResourceFailureException("Store unavailable"));
        var attempt = request("GET", "/api/me", "192.0.2.1");
        assertThat(attempt.chain().getRequest()).isNull();
        assertThat(attempt.response().getStatus()).isEqualTo(503);
        assertThat(attempt.response().getHeader("Retry-After")).isEqualTo("1");
    }

    @Test
    void publicAuthenticationPreflightAndAnonymousTrafficAreNotChargedHere() throws Exception {
        authenticate("account-one", "CUSTOMER");
        request("GET", "/api/public/destinations", "192.0.2.1");
        request("POST", "/api/auth/login", "192.0.2.1");
        request("OPTIONS", "/api/customer/profile", "192.0.2.1");
        SecurityContextHolder.clearContext();
        request("GET", "/api/me", "192.0.2.1");
        verifyNoInteractions(limiter);
    }

    @Test
    void disabledModeDoesNotUseTheCounterStore() throws Exception {
        filter = new AccountRateLimitFilter(properties(false, ""), limiter);
        authenticate("account-one", "CUSTOMER");
        assertThat(request("GET", "/api/me", "192.0.2.1").chain().getRequest()).isNotNull();
        verifyNoInteractions(limiter);
    }

    @Test
    void enabledModeRequiresASecretAndConfigurationDoesNotPrintIt() {
        assertThatThrownBy(() -> properties(true, ""))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(properties(true, HASH_KEY).toString()).doesNotContain(HASH_KEY);
    }

    private static AccountRateLimitProperties properties(boolean enabled, String key) {
        return new AccountRateLimitProperties(
                enabled, key, 300, 60, 600, 120, 1200, 30, 10, 300, 60, 3000, 600);
    }

    @ParameterizedTest
    @CsvSource({
            "FRONTEND,frontend,GET,/api/frontend/pages,frontend.read,3000",
            "FRONTEND,frontend,POST,/api/frontend/pages,frontend.write,600",
            "SERVICE,channel-service,GET,/api/admin/catalog/channel-sources/example,service.read,3000",
            "SERVICE,channel-service,POST,/api/admin/catalog/channel-sources/example,service.write,600"
    })
    void serviceCredentialsUseTheirOwnAllowance(String role, String principal, String method,
            String path, String policy, int allowance) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + role))));
        assertThat(request(method, path, "192.0.2.1").chain().getRequest()).isNotNull();
        verify(limiter).acquire(eq(policy), anyString(), eq(allowance), eq(WINDOW));
    }

    @Test
    void guestAndCustomerWithTheSameSubjectHaveDifferentHashes() throws Exception {
        authenticate("same-subject", "GUEST");
        request("GET", "/api/media/example", "192.0.2.1");
        authenticate("same-subject", "CUSTOMER");
        request("GET", "/api/media/example", "192.0.2.1");
        var hashes = ArgumentCaptor.forClass(String.class);
        verify(limiter, times(2)).acquire(
                eq("account.media"), hashes.capture(), eq(1200), eq(WINDOW));
        assertThat(hashes.getAllValues().getFirst()).isNotEqualTo(hashes.getAllValues().getLast());
    }

    private static void authenticate(String subject, String role) {
        var jwt = Jwt.withTokenValue("test-token").header("alg", "RS256").subject(subject).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private Attempt request(String method, String path, String address) throws Exception {
        var request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(address);
        request.addHeader("X-Forwarded-For", address);
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return new Attempt(response, chain);
    }

    private record Attempt(MockHttpServletResponse response, MockFilterChain chain) {}
}
