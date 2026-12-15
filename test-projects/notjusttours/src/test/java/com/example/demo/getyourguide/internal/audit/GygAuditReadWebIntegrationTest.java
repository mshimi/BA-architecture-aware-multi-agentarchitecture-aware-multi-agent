package com.example.demo.getyourguide.internal.audit;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real security chain, Flyway schema and PostgreSQL queries; capture stays disabled. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GygAuditReadWebIntegrationTest {
    private static org.springframework.test.web.servlet.request.RequestPostProcessor csrf() {
        return request -> {
            request.setCookies(new jakarta.servlet.http.Cookie("XSRF-TOKEN", "test-csrf"));
            request.addHeader("X-XSRF-TOKEN", "test-csrf");
            return request;
        };
    }
    private static final String BASE = "/api/admin/audit/gyg";
    private static final UUID LOW = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID HIGH = UUID.fromString("00000000-0000-0000-0000-000000000002");
    @Autowired MockMvc mvc;
    @Autowired TokenService tokens;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach void clean() { jdbc.update("delete from gyg_request_audit"); }

    private String token(String... permissions) {
        return "Bearer " + tokens.issue(new AuthenticatedUser(UUID.randomUUID(), new Email("gyg-audit@example.com"),
                "Audit reader", Role.ADMIN, null, false), Set.of(permissions));
    }

    private void seed(UUID id, String instant, ChannelEnvironment env, String endpoint, int status, String error, boolean failed) {
        var request = new GygRequestAuditEvent.Body(GygRequestAuditEvent.BodyState.JSON,
                "{\"data\":{\"productId\":\"gyg-test\",\"bookingReference\":\"B-1\",\"gygBookingReference\":\"GYG-1\",\"reservationReference\":\"R-1\"},\"_redactedFields\":2}", 200);
        var response = new GygRequestAuditEvent.Body(GygRequestAuditEvent.BodyState.TOO_LARGE, null, 70000);
        var event = new GygRequestAuditEvent(1, id, Instant.parse(instant), env, "POST", endpoint, Map.of(), Map.of(),
                status, error, 1_500_000, failed, request, response);
        jdbc.update("""
                insert into gyg_request_audit
                (id,occurred_at,environment,method,endpoint,http_status,error_code,unhandled_failure,duration_nanos,
                 product_id,booking_reference,gyg_booking_reference,reservation_reference,event)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,cast(? as jsonb))
                """, id, Timestamp.from(event.occurredAt()), env.name(), event.method(), endpoint, status, error, failed,
                event.durationNanos(), "gyg-test", "B-1", "GYG-1", "R-1", JsonMapper.builder().build().writeValueAsString(event));
    }

    private void success(UUID id, String when) { seed(id, when, ChannelEnvironment.PRODUCTION, "/1/book", 200, null, false); }

    @Test void bothRoutesRequireTheAuditPermission() throws Exception {
        success(LOW, "2026-09-20T12:00:00Z");
        for (String route : new String[]{BASE, BASE + "/" + LOW}) {
            mvc.perform(get(route)).andExpect(status().isUnauthorized());
            mvc.perform(get(route).header("Authorization", token())).andExpect(status().isForbidden());
            mvc.perform(get(route).header("Authorization", token("MANAGE_ADMINS"))).andExpect(status().isForbidden());
            mvc.perform(get(route).header("Authorization", token("VIEW_AUDIT_LOG")))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"));
        }
    }

    @Test void summaryIsLightweightAndDetailPreservesSanitizedCaptureMetadata() throws Exception {
        success(LOW, "2026-09-20T12:00:00Z");
        String auth = token("VIEW_AUDIT_LOG");
        mvc.perform(get(BASE).header("Authorization", auth))
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].durationMs").value(1.5))
                .andExpect(jsonPath("$.items[0].recordedAt").exists()).andExpect(jsonPath("$.items[0].event").doesNotExist())
                .andExpect(jsonPath("$.items[0].request").doesNotExist());
        mvc.perform(get(BASE + "/" + LOW).header("Authorization", auth))
                .andExpect(jsonPath("$.summary.id").value(LOW.toString()))
                .andExpect(jsonPath("$.event.request.json").value(org.hamcrest.Matchers.containsString("_redactedFields")))
                .andExpect(jsonPath("$.event.response.state").value("TOO_LARGE"))
                .andExpect(jsonPath("$.event.response.observedBytes").value(70000))
                .andExpect(jsonPath("$.event.response.json").doesNotExist());
        mvc.perform(get(BASE + "/" + UUID.randomUUID()).header("Authorization", auth)).andExpect(status().isNotFound());
    }

    @Test void failureFilterIncludesGygErrorsInsideHttp200AndUnhandledFailures() throws Exception {
        success(LOW, "2026-09-20T12:00:00Z");
        seed(HIGH, "2026-09-20T13:00:00Z", ChannelEnvironment.PRODUCTION, "/1/book", 200, "INVALID_PRODUCT", false);
        seed(UUID.randomUUID(), "2026-09-20T14:00:00Z", ChannelEnvironment.PRODUCTION, "/1/book", 503, null, false);
        seed(UUID.randomUUID(), "2026-09-20T15:00:00Z", ChannelEnvironment.PRODUCTION, "/1/book", 200, null, true);
        mvc.perform(get(BASE).param("outcome", "FAILURE").header("Authorization", token("VIEW_AUDIT_LOG")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(3));
        mvc.perform(get(BASE).param("outcome", "SUCCESS").header("Authorization", token("VIEW_AUDIT_LOG")))
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].id").value(LOW.toString()));
    }

    @Test void exactFiltersAndReferenceAlternativesNarrowAndDoNotInterpretSql() throws Exception {
        success(LOW, "2026-09-20T12:00:00Z");
        seed(HIGH, "2026-09-20T13:00:00Z", ChannelEnvironment.SANDBOX, "/1/reserve", 200, null, false);
        String auth = token("VIEW_AUDIT_LOG");
        mvc.perform(get(BASE).param("environment", "SANDBOX").param("endpoint", "/1/reserve")
                        .param("productId", " gy g-missing ").header("Authorization", auth)).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get(BASE).param("environment", "SANDBOX").param("endpoint", "/1/reserve")
                        .param("productId", " gyg-test ").header("Authorization", auth))
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].id").value(HIGH.toString()));
        for (String reference : new String[]{"B-1", "GYG-1", "R-1"})
            mvc.perform(get(BASE).param("reference", reference).header("Authorization", auth)).andExpect(jsonPath("$.total").value(2));
        for (String filter : new String[]{"reference", "productId", "endpoint"})
            mvc.perform(get(BASE).param(filter, "' OR 1=1 --").header("Authorization", auth)).andExpect(jsonPath("$.total").value(0));
    }

    @Test void utcDaysAreInclusiveAndPagingHasAnIdTieBreak() throws Exception {
        success(LOW, "2026-09-20T00:00:00Z");
        success(HIGH, "2026-09-20T00:00:00Z");
        success(UUID.randomUUID(), "2026-09-19T23:59:59.999999Z");
        success(UUID.randomUUID(), "2026-09-21T00:00:00Z");
        String auth = token("VIEW_AUDIT_LOG");
        for (int page = 0; page <= 2; page++) {
            var result = mvc.perform(get(BASE).param("from", "2026-09-20").param("till", "2026-09-20")
                    .param("page", String.valueOf(page)).param("size", "1").header("Authorization", auth))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2)).andExpect(jsonPath("$.page").value(page));
            if (page < 2) result.andExpect(jsonPath("$.items[0].id").value((page == 0 ? HIGH : LOW).toString()));
            else result.andExpect(jsonPath("$.items").isEmpty());
        }
    }

    @Test void invalidFiltersAreBadRequests() throws Exception {
        String auth = token("VIEW_AUDIT_LOG");
        for (var invalid : Map.of("size", "101", "page", "-1", "outcome", "OTHER", "environment", "OTHER", "from", "bad-date", "productId", "x".repeat(161)).entrySet())
            mvc.perform(get(BASE).param(invalid.getKey(), invalid.getValue()).header("Authorization", auth)).andExpect(status().isBadRequest());
        mvc.perform(get(BASE).param("from", "2026-09-21").param("till", "2026-09-20").header("Authorization", auth)).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/invalid-id").header("Authorization", auth)).andExpect(status().isBadRequest());
    }

    @Test void cleanupRequiresItsOwnPermissionCsrfExplicitConfirmationAndPreviewCount() throws Exception {
        success(LOW, "2026-09-20T12:00:00Z");
        String body = "{\"environment\":\"PRODUCTION\",\"from\":\"2026-09-20\",\"till\":\"2026-09-20\",\"expectedCount\":1,\"confirm\":true}";
        for (String permission : new String[]{"VIEW_AUDIT_LOG", "MANAGE_ADMINS"}) {
            mvc.perform(post(BASE+"/cleanup/preview").with(csrf()).header("Authorization",token(permission))
                    .contentType("application/json").content(body)).andExpect(status().isForbidden());
            mvc.perform(delete(BASE+"/cleanup").with(csrf()).header("Authorization",token(permission))
                    .contentType("application/json").content(body)).andExpect(status().isForbidden());
        }
        var auth = token("DELETE_GYG_AUDIT");
        mvc.perform(delete(BASE+"/cleanup").header("Authorization",auth).contentType("application/json").content(body))
                .andExpect(status().isForbidden());
        mvc.perform(post(BASE+"/cleanup/preview").with(csrf()).header("Authorization",auth)
                .contentType("application/json").content(body)).andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        mvc.perform(delete(BASE+"/cleanup").with(csrf()).header("Authorization",auth).contentType("application/json")
                .content(body.replace("\"confirm\":true","\"confirm\":false"))).andExpect(status().isBadRequest());
        mvc.perform(delete(BASE+"/cleanup").with(csrf()).header("Authorization",auth).contentType("application/json")
                .content(body.replace("\"expectedCount\":1","\"expectedCount\":0"))).andExpect(status().isConflict());
        mvc.perform(delete(BASE+"/cleanup").with(csrf()).header("Authorization",auth).contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.deletedCount").value(1));
        mvc.perform(get(BASE).header("Authorization",token("VIEW_AUDIT_LOG"))).andExpect(jsonPath("$.total").value(0));
    }

    @Test void cleanupRejectsMissingEnvironmentAndInvalidOrUnboundedDates() throws Exception {
        for (String body : new String[]{"{}", "{\"environment\":\"PRODUCTION\"}",
                "{\"environment\":\"PRODUCTION\",\"from\":\"2026-09-21\",\"till\":\"2026-09-20\"}",
                "{\"from\":\"2026-09-20\",\"till\":\"2026-09-21\"}"})
            mvc.perform(post(BASE+"/cleanup/preview").with(csrf()).header("Authorization",token("DELETE_GYG_AUDIT"))
                    .contentType("application/json").content(body)).andExpect(status().isBadRequest());
    }
}
