package com.example.demo.security.internal.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class RegistrationAttemptFilterTest {

    private static final String KEY = "test-only-registration-hashing-secret-123456";
    private JdbcTemplate jdbc;
    private RegistrationAttemptFilter filter;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        var manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        filter = new RegistrationAttemptFilter(
                new RegistrationLoggingProperties(true, KEY),
                new PublicRateLimitProperties(false, "", "", 300, 60, 1200, 60, 3000),
                jdbc, manager);
    }

    @ParameterizedTest
    @CsvSource({"201,CREATED", "429,RATE_LIMITED", "403,REJECTED", "400,INVALID", "503,ERROR"})
    void recordsOutcomesWithoutReadingOrPersistingSensitiveBodyContent(int status, String outcome)
            throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/auth/register");
        byte[] body = "{\"password\":\"private-password-marker\"}".getBytes(StandardCharsets.UTF_8);
        request.setContent(body);
        request.addHeader("User-Agent", "example-agent");
        request.addHeader("X-Forwarded-For", "192.0.2.99");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> {
            filter.observeInput(request, "person@example.com", "private-honeypot-marker");
            if (status == 201) {
                filter.observeCreated(request, UUID.randomUUID(), true);
            }
            response.setStatus(status);
        });
        var arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(contains("insert into registration_attempts"), arguments.capture());
        Object[] values = arguments.getValue();
        assertThat(values[3]).isEqualTo(status);
        assertThat(values[4]).isEqualTo(outcome);
        assertThat(values[5]).isNull();
        assertThat(values[6].toString()).matches("[0-9a-f]{64}");
        assertThat(values[7].toString()).matches("[0-9a-f]{64}");
        assertThat(values[10]).isEqualTo(true);
        assertThat(Arrays.toString(values)).doesNotContain(
                "person@example.com", "private-password-marker", "private-honeypot-marker",
                "192.0.2.99", "example-agent");
        assertThat(request.getInputStream().readAllBytes()).isEqualTo(body);
    }

    @Test
    void databaseFailureDoesNotReplaceTheResponse() throws Exception {
        when(jdbc.update(anyString(), any(Object[].class)))
                .thenThrow(new DataAccessResourceFailureException("Unavailable"));
        var request = new MockHttpServletRequest("POST", "/api/auth/register");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> response.setStatus(201));
        assertThat(response.getStatus()).isEqualTo(201);
    }

    @Test
    void recordsUnhandledFailuresWithoutSwallowingThem() {
        var request = new MockHttpServletRequest("POST", "/api/auth/register");
        var response = new MockHttpServletResponse();
        assertThatThrownBy(() -> filter.doFilter(request, response, (req, res) -> {
            throw new IllegalStateException("original-failure");
        })).isInstanceOf(IllegalStateException.class).hasMessage("original-failure");
        var arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(contains("insert into registration_attempts"), arguments.capture());
        assertThat(arguments.getValue()[3]).isEqualTo(500);
        assertThat(arguments.getValue()[4]).isEqualTo("ERROR");
    }

    @Test
    void ignoresOtherEndpoints() throws Exception {
        filter.doFilter(new MockHttpServletRequest("POST", "/api/auth/login"),
                new MockHttpServletResponse(), (req, res) -> {});
        verifyNoInteractions(jdbc);
    }

    @Test
    void validatesAndRedactsTheHashingSecret() {
        assertThatThrownBy(() -> new RegistrationLoggingProperties(true, ""))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new RegistrationLoggingProperties(true, KEY).toString()).doesNotContain(KEY);
    }
}
