package com.example.demo.pushnotification.web;

import com.example.demo.pushnotification.domain.NotificationType;
import java.io.IOException;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Holds the open Server-Sent-Events streams customers have subscribed to and fans a notification out to every
 * stream a given customer has open. In-memory and <strong>node-local</strong>: an emitter lives only on the
 * instance that accepted the subscription, so {@link #push} reaches the browsers connected to this node — fine for a
 * single instance; a multi-node deployment would front this with a shared bus (e.g. Redis pub/sub). Emitters are
 * self-evicting: completion, timeout and error all drop the entry.
 *
 * <p>Public within the module so both the {@link PushNotificationController} (which opens streams) and future event
 * listeners (which push) can use it; still {@code internal}, so it is not part of the notification module's API.
 */
@Component
public class PushNotificationRegistry {

    private static final Logger log = LoggerFactory.getLogger(PushNotificationRegistry.class);

    /** How long an idle stream is held open before the client must reconnect (the browser {@code EventSource} retries). */
    private static final long STREAM_TIMEOUT_MS = 30 * 60 * 1000L;

    /** Keep-alive cadence: a comment sent this often stops idle streams being dropped by proxies / the dev server. */
    private static final long HEARTBEAT_MS = 20 * 1000L;

    private final Map<UUID, Collection<SseEmitter>> streams = new ConcurrentHashMap<>();

    /** Open a new SSE stream for {@code customerId}; the returned emitter is registered until it completes. */
    public SseEmitter open(UUID customerId) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        streams.computeIfAbsent(customerId, id -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> remove(customerId, emitter));
        emitter.onTimeout(() -> {
            emitter.complete();
            remove(customerId, emitter);
        });
        emitter.onError(error -> remove(customerId, emitter));
        try {
            // A first event confirms the stream is open (and flushes headers past any buffering proxy).
            emitter.send(SseEmitter.event().name("connected").data(customerId.toString()));
        } catch (IOException e) {
            remove(customerId, emitter);
        }
        return emitter;
    }

    /**
     * Push {@code payload} to every stream {@code customerId} currently has open, under the SSE event name of
     * {@code eventType} (so the frontend can listen per kind, e.g. {@code addEventListener("SUPPORT_REPLY", …)}).
     */
    public void push(UUID customerId, NotificationType eventType, Object payload) {
        Collection<SseEmitter> open = streams.get(customerId);
        if (open == null) {
            return;
        }
        for (SseEmitter emitter : open) {
            try {
                emitter.send(SseEmitter.event().name(eventType.name()).data(payload));
            } catch (IOException e) {
                log.debug("dropping a closed push stream for customer {}", customerId);
                remove(customerId, emitter);
            }
        }
    }

    /**
     * Keep idle streams alive: send an SSE comment to every open emitter on a fixed cadence, so a proxy (or the Next
     * dev server) doesn't close a connection that has had no notifications for a while. A comment ({@code :keepalive})
     * is ignored by the browser {@code EventSource}; a closed/failed emitter is evicted.
     */
    @Scheduled(fixedRate = HEARTBEAT_MS)
    void heartbeat() {
        streams.forEach((customerId, open) -> {
            for (SseEmitter emitter : open) {
                try {
                    emitter.send(SseEmitter.event().comment("keepalive"));
                } catch (IOException | IllegalStateException dead) {
                    remove(customerId, emitter);
                }
            }
        });
    }

    private void remove(UUID customerId, SseEmitter emitter) {
        Collection<SseEmitter> open = streams.get(customerId);
        if (open != null) {
            open.remove(emitter);
        }
    }
}
