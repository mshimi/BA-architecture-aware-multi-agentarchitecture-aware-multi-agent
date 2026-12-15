package com.example.demo.getyourguide.internal.audit;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GygAuditDeliveryTest {
    final JsonMapper mapper = JsonMapper.builder().build();
    final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    final GygAuditStore store = mock(GygAuditStore.class);
    final GygAuditPushController push = new GygAuditPushController(store, settings(), meters);
    static GygAuditConfiguration.Settings settings() {
        return new GygAuditConfiguration.Settings("projects/test-project/topics/gyg-audit",
                "projects/test-project/subscriptions/gyg-audit-db", null,
                "https://backend.example/internal/getyourguide/audit-push", "gyg-push@test-project.iam.gserviceaccount.com");
    }
    static GygRequestAuditEvent event() {
        return new GygRequestAuditEvent(1, UUID.randomUUID(), Instant.parse("2026-09-21T12:00:00Z"),
                ChannelEnvironment.PRODUCTION, "POST", "/1/book", Map.of(), Map.of(), 200, null, 1234, false,
                new GygRequestAuditEvent.Body(GygRequestAuditEvent.BodyState.JSON,
                        "{\"data\":{\"productId\":\"gyg-123\",\"gygBookingReference\":\"GYG-B-1\",\"reservationReference\":\"NJT-R-1\"}}", 100),
                new GygRequestAuditEvent.Body(GygRequestAuditEvent.BodyState.JSON,
                        "{\"data\":{\"bookingReference\":\"NJT-B-1\"}}", 44));
    }
    MockHttpServletRequest request(String json, String subscription) {
        var request = new MockHttpServletRequest();
        request.setContent(mapper.writeValueAsBytes(Map.of("subscription", subscription, "message", Map.of(
                "messageId", "message-1", "data", Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8))))));
        return request;
    }
    @Test void disabledConfigurationNeedsNoCredentialsAndCreatesNoPublisherOrCron() {
        new org.springframework.boot.test.context.runner.ApplicationContextRunner()
                .withUserConfiguration(GygAuditConfiguration.class).run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(GygRequestAuditEvent.Delivery.class);
                    assertThat(context).doesNotHaveBean(com.example.demo.shared.cron.CronJob.class);
                });
    }
    @Test void validatesConfigurationBeforeStartup() {
        var s = settings();
        assertThatThrownBy(() -> new GygAuditConfiguration.Settings("https://other-host", s.subscription(), null, s.pushAudience(), s.pushServiceAccount()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GygAuditConfiguration.Settings(s.topic(), s.subscription(), java.time.Duration.ofMinutes(1), s.pushAudience(), s.pushServiceAccount()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GygAuditConfiguration.Settings(s.topic(), s.subscription(), null, "http://example", s.pushServiceAccount()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GygAuditConfiguration.Settings(s.topic(), s.subscription(), null, s.pushAudience(), "user@example.com"))
                .isInstanceOf(IllegalArgumentException.class);
    }
    @Test void acknowledgesOnlyAfterCommitAndDatabaseFailureReturnsRetryable503() throws Exception {
        var event = event(); var json = mapper.writeValueAsString(event);
        assertThat(push.receive(request(json, settings().subscription())).getStatusCode().value()).isEqualTo(204);
        verify(store).save(List.of(event));
        doThrow(new IllegalStateException("database unavailable")).when(store).save(anyList());
        assertThat(push.receive(request(json, settings().subscription())).getStatusCode().value()).isEqualTo(503);
        assertThat(meters.get("gyg.audit.delivery.failed").counter().count()).isEqualTo(1);
    }
    @Test void rejectsPoisonUnknownSchemaAndWrongSubscriptionWithoutAcknowledging() throws Exception {
        for (String json : List.of("not-json", mapper.writeValueAsString(event()).replace("\"schemaVersion\":1", "\"schemaVersion\":2")))
            assertThat(push.receive(request(json, settings().subscription())).getStatusCode().value()).isEqualTo(400);
        assertThat(push.receive(request(mapper.writeValueAsString(event()), "projects/other/subscriptions/other")).getStatusCode().value()).isEqualTo(400);
        verifyNoInteractions(store);
    }
    @Test void rejectsOversizedAndMalformedEnvelopes() throws Exception {
        var request = new MockHttpServletRequest(); request.setContent(new byte[400_000]);
        assertThat(push.receive(request).getStatusCode().value()).isEqualTo(413);
        request.setContent("{\"subscription\":\"projects/test-project/subscriptions/gyg-audit-db\",\"message\":{\"messageId\":\"1\",\"data\":\"!!!\"}}".getBytes(StandardCharsets.UTF_8));
        assertThat(push.receive(request).getStatusCode().value()).isEqualTo(400);
        verifyNoInteractions(store);
    }
    @Test void validatesIssuerAudienceVerifiedServiceAccountAndExpiry() {
        var now = Instant.now();
        var claims = new HashMap<String,Object>(Map.of("iss", "https://accounts.google.com", "aud", List.of(settings().pushAudience()),
                "email", settings().pushServiceAccount(), "email_verified", true, "exp", now.plusSeconds(300), "iat", now.minusSeconds(600)));
        var validator = GygAuditPushSecurity.validator(settings());
        assertThat(validator.validate(Jwt.withTokenValue("test").header("alg","RS256").claims(c -> c.putAll(claims)).build()).hasErrors()).isFalse();
        for (var change : Map.<String,Object>of("iss", "https://attacker.example", "aud", List.of("another-audience"),
                "email", "other@test-project.iam.gserviceaccount.com", "email_verified", false, "exp", now.minusSeconds(300)).entrySet()) {
            var invalid = new HashMap<>(claims); invalid.put(change.getKey(), change.getValue());
            var jwt = Jwt.withTokenValue("test").header("alg","RS256").claims(c -> c.putAll(invalid)).build();
            assertThat(validator.validate(jwt).hasErrors()).as(change.getKey()).isTrue();
        }
    }
    @Test void publishingRequiresAcknowledgementAndDoesNotLeakTransportErrors() throws Exception {
        var client = mock(HttpClient.class);
        @SuppressWarnings("unchecked") HttpResponse<byte[]> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("{\"messageIds\":[\"accepted\"]}".getBytes(StandardCharsets.UTF_8));
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        var publisher = new GygPubSubAuditQueue(settings(), client, () -> "test-token", meters);
        publisher.publish(event());
        var captured = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(client).send(captured.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(captured.getValue().uri().toString()).endsWith("/topics/gyg-audit:publish");
        when(response.body()).thenReturn("{}".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> publisher.publish(event())).hasMessageContaining("INVALID_RESPONSE");
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenThrow(new HttpTimeoutException("secret"));
        assertThatThrownBy(() -> publisher.publish(event())).hasMessage("GYG audit publisher failed: TIMEOUT");
    }
}
