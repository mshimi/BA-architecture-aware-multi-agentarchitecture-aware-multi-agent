package com.example.demo.getyourguide.internal.audit;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.DefaultApplicationArguments;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GygAuditPublisherStartupTest {
    final HttpClient client = mock(HttpClient.class);
    final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    GygPubSubAuditQueue publisher() {
        return new GygPubSubAuditQueue(GygAuditDeliveryTest.settings(), client, () -> "private-token", meters);
    }
    @SuppressWarnings("unchecked")
    HttpResponse<byte[]> response(int status, String body) {
        HttpResponse<byte[]> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body.getBytes(StandardCharsets.UTF_8));
        return response;
    }
    @Test void startupRetriesTransientFailuresButNormalPublishingDoesNot() throws Exception {
        var unavailable = response(503, "private remote detail");
        var ready = response(200, "{\"permissions\":[\"pubsub.topics.publish\"]}");
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new HttpConnectTimeoutException("private remote detail"))
                .thenReturn(unavailable)
                .thenReturn(ready);
        var publisher = publisher();
        new GygAuditConfiguration().gygAuditPublisherStartup(publisher).run(new DefaultApplicationArguments());
        var requests = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(client, times(3)).send(requests.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(requests.getAllValues()).allSatisfy(request -> {
            assertThat(request.uri().toString()).endsWith(":testIamPermissions");
            assertThat(request.timeout()).contains(Duration.ofSeconds(10));
        });
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new HttpTimeoutException("private timeout"));
        assertThatThrownBy(() -> publisher.publish(GygAuditDeliveryTest.event())).hasMessageContaining("TIMEOUT");
        verify(client, times(4)).send(requests.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(requests.getValue().timeout()).contains(Duration.ofSeconds(1));
        assertThat(meters.get("gyg.audit.startup").tag("outcome", "ready").counter().count()).isEqualTo(1);
    }
    @Test void startupStopsAfterThreeTransientFailuresAndPreventsRunnerCompletion() throws Exception {
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new IOException("private network error"));
        assertThatThrownBy(() -> new GygAuditConfiguration().gygAuditPublisherStartup(publisher())
                .run(new DefaultApplicationArguments())).hasMessage("GYG audit publisher failed: TRANSPORT");
        verify(client, times(3)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        assertThat(meters.find("gyg.audit.startup").counter()).isNull();
    }
    @Test void deniedOrMissingPublishPermissionFailsWithoutRetryingOrPublishing() throws Exception {
        for (var reply : List.of(response(403, "private IAM detail"), response(200, "{}"))) {
            reset(client);
            when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(reply);
            assertThatThrownBy(() -> publisher().initialize()).isInstanceOf(GygPubSubAuditQueue.DeliveryFailure.class);
            var request = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
            verify(client).send(request.capture(), any(HttpResponse.BodyHandler.class));
            assertThat(request.getValue().uri().toString()).endsWith(":testIamPermissions");
        }
    }
    @Test void diagnosticsContainOnlySafeCategoriesAndNoExceptionOrCredentialDetails() throws Exception {
        var logger = (Logger) LoggerFactory.getLogger(GygPubSubAuditQueue.class);
        var appender = new ListAppender<ILoggingEvent>(); appender.start(); logger.addAppender(appender);
        try {
            when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                    .thenThrow(new HttpTimeoutException("private-token secret-payload"));
            assertThatThrownBy(() -> publisher().publish(GygAuditDeliveryTest.event()))
                    .hasMessage("GYG audit publisher failed: TIMEOUT").hasNoCause();
            var credentialFailure = new GygPubSubAuditQueue(GygAuditDeliveryTest.settings(), client,
                    () -> { throw new IOException("private-token secret-payload"); }, meters);
            assertThatThrownBy(credentialFailure::initialize).hasMessageContaining("CREDENTIALS").hasNoCause();
            assertThat(appender.list).hasSize(2).allSatisfy(log -> {
                assertThat(log.getFormattedMessage()).contains("phase=", "reason=", "elapsedMs=")
                        .doesNotContain("private-token", "secret-payload");
                assertThat(log.getThrowableProxy()).isNull();
            });
            assertThat(meters.get("gyg.audit.publisher.failure").tags("phase", "publish", "reason", "TIMEOUT")
                    .counter().count()).isEqualTo(1);
        } finally { logger.detachAppender(appender); appender.stop(); }
    }
    @Test void invalidReplyAndInterruptionAreClassifiedWithoutLosingInterruptFlag() throws Exception {
        var invalid = response(200, "secret malformed response");
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(invalid);
        assertThatThrownBy(() -> publisher().publish(GygAuditDeliveryTest.event())).hasMessageContaining("INVALID_RESPONSE");
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new InterruptedException("private detail"));
        try {
            assertThatThrownBy(() -> publisher().initialize()).hasMessageContaining("INTERRUPTED");
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally { Thread.interrupted(); }
    }
    @Test void slowFirstExchangeCompletesBeforeReadinessAndFollowingPublishKeepsShortDeadline() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var paths = java.util.Collections.synchronizedList(new ArrayList<String>());
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath(); paths.add(path);
            exchange.getRequestBody().readAllBytes();
            boolean startup = path.endsWith(":testIamPermissions");
            if (startup) {
                try { Thread.sleep(1300); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            }
            var bytes = (startup ? "{\"permissions\":[\"pubsub.topics.publish\"]}" : "{\"messageIds\":[\"accepted\"]}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        try (var realClient = HttpClient.newHttpClient()) {
            when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenAnswer(call -> {
                HttpRequest original = call.getArgument(0);
                var redirected = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + original.uri().getPath()))
                        .timeout(original.timeout().orElseThrow()).POST(original.bodyPublisher().orElseThrow()).build();
                HttpResponse.BodyHandler<byte[]> handler = call.getArgument(1);
                return realClient.send(redirected, handler);
            });
            var publisher = publisher();
            new GygAuditConfiguration().gygAuditPublisherStartup(publisher).run(new DefaultApplicationArguments());
            publisher.publish(GygAuditDeliveryTest.event());
            assertThat(paths).containsExactly("/v1/projects/test-project/topics/gyg-audit:testIamPermissions",
                    "/v1/projects/test-project/topics/gyg-audit:publish");
            assertThat(meters.get("gyg.audit.publish").tag("outcome", "accepted").counter().count()).isEqualTo(1);
        } finally { server.stop(0); }
    }
}
