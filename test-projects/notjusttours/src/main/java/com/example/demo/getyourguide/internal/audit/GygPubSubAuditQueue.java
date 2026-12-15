package com.example.demo.getyourguide.internal.audit;

import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Pub/Sub REST transport using ADC. No database, in-memory backlog, or request-thread retry loop. */
final class GygPubSubAuditQueue implements GygAuditQueue, AutoCloseable {
    static final int MAX_EVENT_BYTES = 256 * 1024;
    private static final int MAX_REPLY_BYTES = 16 * 1024;
    static final Duration STARTUP_TIMEOUT = Duration.ofSeconds(10);
    private static final String PUBLISH_PERMISSION = "pubsub.topics.publish";
    enum Reason {
        CAPACITY, EVENT_TOO_LARGE, CREDENTIALS, CONNECT_TIMEOUT, TIMEOUT, TRANSPORT,
        INTERRUPTED, HTTP_REJECTED, INVALID_RESPONSE, PERMISSION_MISSING, UNEXPECTED
    }
    static final class DeliveryFailure extends IllegalStateException {
        final Reason reason;
        final int status;
        DeliveryFailure(Reason reason, int status) {
            super("GYG audit publisher failed: " + reason + (status == 0 ? "" : " (HTTP " + status + ")"));
            this.reason = reason; this.status = status;
        }
        boolean retryableAtStartup() {
            return reason == Reason.CONNECT_TIMEOUT || reason == Reason.TIMEOUT || reason == Reason.TRANSPORT
                    || (reason == Reason.HTTP_REJECTED && (status == 429 || status >= 500));
        }
    }
    @FunctionalInterface interface AccessToken { String get() throws IOException; }
    private final GygAuditConfiguration.Settings settings;
    private final HttpClient client;
    private final AccessToken token;
    private final MeterRegistry meters;
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final Semaphore publishers = new Semaphore(16);

    GygPubSubAuditQueue(GygAuditConfiguration.Settings settings, HttpClient client, AccessToken token, MeterRegistry meters) {
        this.settings = settings; this.client = client; this.token = token; this.meters = meters;
    }

    /** Warm the authenticated connection without publishing fake audit records or changing IAM.
     * This is a readiness preflight, not an authorization boundary: real publishes still enforce IAM.
     */
    void initialize() {
        for (int attempt = 1; attempt <= 3; attempt++) {
            long started = System.nanoTime();
            try {
                var result = post(settings.topic() + ":testIamPermissions",
                        Map.of("permissions", List.of(PUBLISH_PERMISSION)), STARTUP_TIMEOUT);
                boolean allowed = false;
                for (var permission : result.path("permissions"))
                    allowed |= PUBLISH_PERMISSION.equals(permission.asString());
                if (!allowed) throw new DeliveryFailure(Reason.PERMISSION_MISSING, 0);
                meters.counter("gyg.audit.startup", "outcome", "ready").increment();
                LoggerFactory.getLogger(getClass()).info("GYG audit publisher preflight ready; attempt={} elapsedMs={}",
                        attempt, Duration.ofNanos(System.nanoTime() - started).toMillis());
                return;
            } catch (RuntimeException failure) {
                var safe = reportFailure("startup", null, started, failure);
                if (attempt == 3 || !safe.retryableAtStartup()) throw safe;
            }
        }
    }

    @Override public void publish(GygRequestAuditEvent event) {
        long started = System.nanoTime();
        boolean acquired = publishers.tryAcquire();
        try {
            if (!acquired) throw new DeliveryFailure(Reason.CAPACITY, 0);
            byte[] json = mapper.writeValueAsBytes(event);
            if (json.length > MAX_EVENT_BYTES) throw new DeliveryFailure(Reason.EVENT_TOO_LARGE, 0);
            var result = post(settings.topic() + ":publish", Map.of("messages", List.of(Map.of(
                    "data", Base64.getEncoder().encodeToString(json),
                    "attributes", Map.of("eventId", event.id().toString(), "schemaVersion", "1")))), settings.publishTimeout());
            if (result.path("messageIds").size() != 1 || result.path("messageIds").get(0).asString().isBlank())
                throw new DeliveryFailure(Reason.INVALID_RESPONSE, 0);
            meters.counter("gyg.audit.publish", "outcome", "accepted").increment();
        } catch (RuntimeException failure) {
            meters.counter("gyg.audit.publish", "outcome", "failed").increment();
            throw reportFailure("publish", event.id(), started, failure);
        } finally {
            if (acquired) publishers.release();
            meters.timer("gyg.audit.publish.duration").record(Duration.ofNanos(System.nanoTime() - started));
        }
    }

    private JsonNode post(String resource, Object body, Duration timeout) {
        final String accessToken;
        try {
            accessToken = token.get();
            if (accessToken == null || accessToken.isBlank()) throw new IOException();
        } catch (IOException | RuntimeException failure) {
            throw new DeliveryFailure(Reason.CREDENTIALS, 0);
        }
        try {
            var request = HttpRequest.newBuilder(URI.create("https://pubsub.googleapis.com/v1/" + resource))
                    .timeout(timeout).header("Authorization", "Bearer " + accessToken)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(body))).build();
            // Publishing returns only message IDs, so a small bounded response is sufficient.
            var response = client.send(request, limitedBody(MAX_REPLY_BYTES));
            if (response.statusCode() < 200 || response.statusCode() >= 300)
                throw new DeliveryFailure(Reason.HTTP_REJECTED, response.statusCode());
            if (response.body().length > MAX_REPLY_BYTES)
                throw new DeliveryFailure(Reason.INVALID_RESPONSE, 0);
            try {
                var result = mapper.readTree(response.body());
                if (result == null || !result.isObject()) throw new DeliveryFailure(Reason.INVALID_RESPONSE, 0);
                return result;
            } catch (RuntimeException invalid) {
                throw new DeliveryFailure(Reason.INVALID_RESPONSE, 0);
            }
        } catch (java.net.http.HttpConnectTimeoutException timeoutFailure) {
            throw new DeliveryFailure(Reason.CONNECT_TIMEOUT, 0);
        } catch (HttpTimeoutException timeoutFailure) {
            throw new DeliveryFailure(Reason.TIMEOUT, 0);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new DeliveryFailure(Reason.INTERRUPTED, 0);
        } catch (IOException ioFailure) {
            throw new DeliveryFailure(Reason.TRANSPORT, 0);
        }
    }

    private DeliveryFailure reportFailure(String phase, java.util.UUID eventId, long started, RuntimeException failure) {
        var safe = failure instanceof DeliveryFailure known ? known : new DeliveryFailure(Reason.UNEXPECTED, 0);
        meters.counter("gyg.audit.publisher.failure", "phase", phase, "reason", safe.reason.name()).increment();
        // Never log exception text/causes, tokens, request/response bodies or arbitrary remote errors.
        LoggerFactory.getLogger(getClass()).error(
                "GYG audit publisher failed; phase={} reason={} httpStatus={} elapsedMs={} eventId={}",
                phase, safe.reason, safe.status, Duration.ofNanos(System.nanoTime() - started).toMillis(), eventId);
        return safe;
    }
    private static HttpResponse.BodyHandler<byte[]> limitedBody(int limit) {
        return info -> new HttpResponse.BodySubscriber<>() {
            private final java.util.concurrent.CompletableFuture<byte[]> body = new java.util.concurrent.CompletableFuture<>();
            private final java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            private java.util.concurrent.Flow.Subscription subscription;
            @Override public java.util.concurrent.CompletionStage<byte[]> getBody() { return body; }
            @Override public void onSubscribe(java.util.concurrent.Flow.Subscription value) {
                subscription = value; value.request(1);
            }
            @Override public void onNext(List<java.nio.ByteBuffer> buffers) {
                long incoming = buffers.stream().mapToLong(java.nio.ByteBuffer::remaining).sum();
                if (bytes.size() + incoming > limit) {
                    subscription.cancel(); body.completeExceptionally(new IOException("GYG audit queue response too large"));
                    return;
                }
                for (var buffer : buffers) {
                    var chunk = new byte[buffer.remaining()]; buffer.get(chunk); bytes.writeBytes(chunk);
                }
                subscription.request(1);
            }
            @Override public void onError(Throwable failure) { body.completeExceptionally(failure); }
            @Override public void onComplete() { body.complete(bytes.toByteArray()); }
        };
    }
    @Override public void close() { client.close(); }
}
