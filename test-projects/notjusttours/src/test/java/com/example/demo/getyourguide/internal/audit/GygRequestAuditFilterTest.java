package com.example.demo.getyourguide.internal.audit;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.*;

/** No application context, event registry, transaction manager, datasource or network is needed to capture. */
class GygRequestAuditFilterTest {
    private final List<GygRequestAuditEvent> events = new ArrayList<>();
    private final GygRequestAuditFilter filter = new GygRequestAuditFilter(ChannelEnvironment.SANDBOX, "/gygtest", events::add);

    @Test void capturesBookingWithoutChangingBodyHeadersStatusOrCommitTiming() throws Exception {
        var request = request("POST", "/gygtest/1/book/", """
                {"data":{"productId":"gyg-123","reservationReference":"NJT-R-1","gygBookingReference":"GYG-1",
                "travelers":[{"firstName":"Alice","email":"alice@example.com"}],"travelerHotel":"Private address",
                "comment":"phone 1234567","unknown":{"secret":"keep-out"}}}
                """);
        request.addHeader("Authorization", "Basic secret-credential");
        request.addHeader("Cookie", "session=secret-cookie");
        var response = new MockHttpServletResponse();
        String body = "{\"data\":{\"bookingReference\":\"NJT-B-1\",\"tickets\":[{\"ticketCode\":\"redeem-me\"}]}}";
        filter.doFilter(request, response, (req, res) -> {
            assertThat(req.getInputStream().readAllBytes()).isEqualTo(request.getContentAsByteArray());
            res.setContentType("application/json");
            ((HttpServletResponse) res).setHeader("X-Original", "unchanged");
            res.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
        });
        assertThat(response.getContentAsString()).isEqualTo(body);
        assertThat(response.isCommitted()).isFalse();
        assertThat(response.getHeader("X-Original")).isEqualTo("unchanged");
        var event = events.getFirst();
        assertThat(events).hasSize(1);
        assertThat(event.environment()).isEqualTo(ChannelEnvironment.SANDBOX);
        assertThat(event.endpoint()).isEqualTo("/1/book");
        assertThat(event.durationNanos()).isPositive();
        assertThat(event.request().json()).contains("gyg-123", "NJT-R-1", "GYG-1", "_redactedFields");
        assertThat(event.response().json()).contains("NJT-B-1");
        assertThat(event.toString()).doesNotContain("Alice", "alice@", "Private address", "1234567", "keep-out",
                "secret-credential", "secret-cookie", "redeem-me");
        assertThat(event.errorCode()).isNull();
    }

    @Test void capturesAuthenticationFailureBeforeControllerWithoutReadingRejectedBody() throws Exception {
        var request = request("POST", "/gygtest/1/book", "{\"password\":\"hidden\"}");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> {
            res.setContentType("application/json");
            res.getWriter().write("{\"errorCode\":\"AUTHORIZATION_FAILURE\",\"errorMessage\":\"secret-input\"}");
        });
        assertThat(events.getFirst().httpStatus()).isEqualTo(200);
        assertThat(events.getFirst().errorCode()).isEqualTo("AUTHORIZATION_FAILURE");
        assertThat(events.getFirst().request().state()).isEqualTo(GygRequestAuditEvent.BodyState.NOT_READ);
        assertThat(events.getFirst().toString()).doesNotContain("hidden", "secret-input");
        assertThat(response.isCommitted()).isFalse();
    }

    @Test void capturesMalformedInputWithoutKeepingItsRawContents() throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/gygtest/1/reserve", "{invalid private-text"), response, (req, res) -> {
            req.getReader().readLine();
            res.setContentType("application/json");
            res.getWriter().write("{\"errorCode\":\"VALIDATION_FAILURE\"}");
        });
        assertThat(events.getFirst().request().state()).isEqualTo(GygRequestAuditEvent.BodyState.INVALID_JSON);
        assertThat(events.getFirst().errorCode()).isEqualTo("VALIDATION_FAILURE");
        assertThat(events.getFirst().toString()).doesNotContain("private-text");
    }

    @Test void boundsLargeBodiesWithoutTruncatingTheActualExchange() throws Exception {
        var input = "{\"data\":{\"comment\":\"" + "x".repeat(100_000) + "\"}}";
        var output = "{\"data\":{\"comment\":\"" + "y".repeat(150_000) + "\"}}";
        var response = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/gygtest/1/book", input), response, (req, res) -> {
            assertThat(req.getInputStream().readAllBytes()).hasSize(input.length());
            res.setContentType("application/json");
            res.getOutputStream().write(output.getBytes(StandardCharsets.UTF_8));
        });
        assertThat(response.getContentAsString()).isEqualTo(output);
        var event = events.getFirst();
        assertThat(event.request().state()).isEqualTo(GygRequestAuditEvent.BodyState.TOO_LARGE);
        assertThat(event.response().state()).isEqualTo(GygRequestAuditEvent.BodyState.TOO_LARGE);
        assertThat(event.request().json()).isNull();
        assertThat(event.response().json()).isNull();
        assertThat(event.response().observedBytes()).isEqualTo(output.length());
    }

    @Test void getQueryAndPathReferencesAreSanitizedWithoutRawUrlOrHeaders() throws Exception {
        var request = request("GET", "/gygtest/1/products/gyg-123/pricing-categories/", "");
        request.addParameter("fromDateTime", "2026-10-01T01:00:00+02:00");
        request.addParameter("productId", "gyg-123");
        request.addParameter("email", "secret@example.com");
        request.setQueryString("token=secret-token");
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {});
        var event = events.getFirst();
        assertThat(event.endpoint()).isEqualTo("/1/products/{productId}/pricing-categories");
        assertThat(event.pathVariables()).containsEntry("productId", "gyg-123");
        assertThat(event.query()).containsEntry("productId", "gyg-123").doesNotContainKey("email");
        assertThat(event.toString()).doesNotContain("secret@example", "secret-token");
        assertThatThrownBy(() -> event.query().put("injected", "value")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test void arbitraryPathsAndNonJsonBodiesAreNotPersisted() throws Exception {
        var request = request("POST", "/gygtest/1/private-address@example.com", "name=Alice&password=secret");
        request.setContentType("text/plain");
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> req.getInputStream().readAllBytes());
        assertThat(events.getFirst().endpoint()).isEqualTo("[UNMATCHED]");
        assertThat(events.getFirst().request().state()).isEqualTo(GygRequestAuditEvent.BodyState.NON_JSON);
        assertThat(events.getFirst().toString()).doesNotContain("Alice", "secret", "private-address");
    }

    @Test void preservesResetAndWriterFlushSemantics() throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/gygtest/1/book", ""), response, (req, res) -> {
            res.setContentType("application/json");
            res.getWriter().write("{\"data\":{\"productId\":\"discarded\"}}");
            res.resetBuffer();
            res.getWriter().write("{\"errorCode\":\"NO_AVAILABILITY\"}");
            res.flushBuffer();
        });
        assertThat(response.isCommitted()).isTrue();
        assertThat(response.getContentAsString()).isEqualTo("{\"errorCode\":\"NO_AVAILABILITY\"}");
        assertThat(events.getFirst().errorCode()).isEqualTo("NO_AVAILABILITY");
        assertThat(events.getFirst().toString()).doesNotContain("discarded");
    }

    @Test void auditFailureCannotReplaceSuccessOrAnExistingApplicationException() throws Exception {
        var broken = new GygRequestAuditFilter(ChannelEnvironment.PRODUCTION, "", e -> { throw new IllegalStateException("offline"); });
        var response = new MockHttpServletResponse();
        broken.doFilter(request("POST", "/1/book", ""), response, (req, res) -> {
            res.setContentType("application/json");
            res.getWriter().write("{\"data\":{}}");
        });
        assertThat(response.getContentAsString()).isEqualTo("{\"data\":{}}");
        var failure = new ServletException("application failure");
        assertThatThrownBy(() -> broken.doFilter(request("POST", "/1/book", ""),
                new MockHttpServletResponse(), (req, res) -> { throw failure; })).isSameAs(failure);
    }

    @Test void recordsUnhandledFailuresAndTransportStatusSeparately() {
        var failure = new ServletException("must not enter audit");
        assertThatThrownBy(() -> filter.doFilter(request("POST", "/gygtest/1/book", ""),
                new MockHttpServletResponse(), (req, res) -> {
                    ((HttpServletResponse) res).setStatus(503);
                    throw failure;
                })).isSameAs(failure);
        assertThat(events.getFirst().unhandledFailure()).isTrue();
        assertThat(events.getFirst().httpStatus()).isEqualTo(503);
        assertThat(events.getFirst().toString()).doesNotContain("must not enter audit");
    }

    @Test void unrelatedRoutesAreUntouchedAndRequestsHaveDistinctEventIds() throws Exception {
        for (String path : List.of("/api/admin/audit", "/1/book", "/gygtest/10/book"))
            filter.doFilter(request("GET", path, ""), new MockHttpServletResponse(), (req, res) -> {
                assertThat(req).isInstanceOf(MockHttpServletRequest.class);
                assertThat(res).isInstanceOf(MockHttpServletResponse.class);
            });
        assertThat(events).isEmpty();
        for (int i = 0; i < 2; i++) filter.doFilter(request("GET", "/gygtest/1/notify", ""),
                new MockHttpServletResponse(), (req, res) -> {});
        assertThat(events).hasSize(2);
        assertThat(events.get(0).id()).isNotEqualTo(events.get(1).id());
    }

    @Test void containerNamesCannotSmugglePersonalDataAndOversizedArraysAreBounded() {
        var sanitizer = new GygAuditSanitizer();
        String body = "{\"data\":{\"bookingItems\":[" + "{\"count\":1},".repeat(110) +
                "{\"count\":2}],\"productDetails\":\"Alice private text\",\"errorMessage\":\"private\"}}";
        var snapshot = sanitizer.body(body.getBytes(StandardCharsets.UTF_8), body.length(), "application/json", false);
        assertThat(snapshot.json()).contains("OMITTED:ITEM_LIMIT", "REDACTED").doesNotContain("Alice", "private");
    }

    private static MockHttpServletRequest request(String method, String path, String body) {
        var request = new MockHttpServletRequest(method, path);
        request.setContentType("application/json");
        request.setCharacterEncoding("UTF-8");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }
}
