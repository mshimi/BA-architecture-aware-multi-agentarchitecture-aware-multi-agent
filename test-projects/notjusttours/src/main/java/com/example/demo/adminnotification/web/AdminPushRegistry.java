package com.example.demo.adminnotification.web;

import com.example.demo.adminnotification.domain.AdminEventType;
import java.io.IOException;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Holds the open Server-Sent-Events streams admins have subscribed to and pushes a broadcast notification to a given
 * admin's streams. In-memory and node-local (an emitter lives only on the instance that accepted the subscription).
 * Exposes {@link #connectedAdminIds()} so the push listener can, per event, deliver only to the connected admins who
 * follow that kind. Emitters self-evict on completion / timeout / error.
 */
@Component
public class AdminPushRegistry {

    private static final Logger log = LoggerFactory.getLogger(AdminPushRegistry.class);
    private static final long STREAM_TIMEOUT_MS = 30 * 60 * 1000L;

    /** Keep-alive cadence: a comment sent this often stops idle streams being dropped by proxies / the dev server. */
    private static final long HEARTBEAT_MS = 20 * 1000L;

    private final Map<UUID, Collection<SseEmitter>> streams = new ConcurrentHashMap<>();

    /** Open a new SSE stream for {@code adminId}; registered until it completes. */
    public SseEmitter open(UUID adminId) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        streams.computeIfAbsent(adminId, id -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> remove(adminId, emitter));
        emitter.onTimeout(() -> {
            emitter.complete();
            remove(adminId, emitter);
        });
        emitter.onError(error -> remove(adminId, emitter));
        try {
            emitter.send(SseEmitter.event().name("connected").data(adminId.toString()));
        } catch (IOException e) {
            remove(adminId, emitter);
        }
        return emitter;
    }

    /** The admins that currently have at least one open stream on this node. */
    public Set<UUID> connectedAdminIds() {
        return Set.copyOf(streams.keySet());
    }

    /** Push {@code payload} to every stream {@code adminId} has open, under the SSE event name of {@code eventType}. */
    public void pushTo(UUID adminId, AdminEventType eventType, Object payload) {
        Collection<SseEmitter> open = streams.get(adminId);
        if (open == null) {
            return;
        }
        for (SseEmitter emitter : open) {
            try {
                emitter.send(SseEmitter.event().name(eventType.name()).data(payload));
            } catch (IOException e) {
                log.debug("dropping a closed admin push stream for {}", adminId);
                remove(adminId, emitter);
            }
        }
    }

    /**
     * Keep idle streams alive: send an SSE comment to every open emitter on a fixed cadence, so a proxy (or the Next
     * dev server) doesn't close a connection that has had no notifications for a while. The comment is ignored by the
     * browser {@code EventSource}; a closed/failed emitter is evicted.
     */
    @Scheduled(fixedRate = HEARTBEAT_MS)
    void heartbeat() {
        streams.forEach((adminId, open) -> {
            for (SseEmitter emitter : open) {
                try {
                    emitter.send(SseEmitter.event().comment("keepalive"));
                } catch (IOException | IllegalStateException dead) {
                    remove(adminId, emitter);
                }
            }
        });
    }

    private void remove(UUID adminId, SseEmitter emitter) {
        Collection<SseEmitter> open = streams.get(adminId);
        if (open != null) {
            open.remove(emitter);
        }
    }
}
