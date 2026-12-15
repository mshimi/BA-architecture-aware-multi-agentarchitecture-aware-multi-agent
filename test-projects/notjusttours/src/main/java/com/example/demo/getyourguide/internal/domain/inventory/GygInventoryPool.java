package com.example.demo.getyourguide.internal.domain.inventory;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/** Canonical channel pool for one source excursion, shared across products and pickup options. */
public final class GygInventoryPool {
    private State state;
    private long version;
    private GygInventoryPool(State state, long version) { this.state=state; this.version=version; }
    public static UUID canonicalId(ChannelEnvironment environment, UUID excursionId) {
        return UUID.nameUUIDFromBytes((environment+":excursion:"+excursionId).getBytes(StandardCharsets.UTF_8));
    }
    public static GygInventoryPool create(ChannelEnvironment environment, UUID excursionId, String label, UUID actor, Instant now) {
        return new GygInventoryPool(new State(canonicalId(environment, excursionId), environment, excursionId,
            checkedLabel(label), new GygSeatLimit(GygSeatLimit.Mode.ALL_AVAILABLE,null), true, actor, now), -1);
    }
    private static String checkedLabel(String label) {
        if (label == null || label.isBlank() || label.length()>200) throw new IllegalArgumentException("Pool name must contain 1–200 characters");
        return label.strip();
    }
    /** Caller validates the proposed default against every materialized day under this pool's lock. */
    public void configure(String label, GygSeatLimit limit, boolean paused, UUID actor, Instant now) {
        state=new State(state.id(),state.environment(),state.excursionId(),checkedLabel(label),Objects.requireNonNull(limit),paused,actor,now);
    }
    public State snapshot() { return state; }
    public long version() { return version; }
    public static GygInventoryPool restore(State state,long version) { return new GygInventoryPool(state,version); }
    public record State(UUID id, ChannelEnvironment environment, UUID excursionId, String label,
                        GygSeatLimit limit, boolean paused, UUID updatedBy, Instant updatedAt) {}
}
