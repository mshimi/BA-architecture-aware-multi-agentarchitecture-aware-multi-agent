package com.example.demo.getyourguide.internal.domain.configuration;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.Optional;
/** DDD repository for the single configuration aggregate in each environment. */
public interface GygConfigurationRepository {
    Optional<GygConfiguration> find(ChannelEnvironment environment);
    /** expectedVersion -1 creates the first configuration; concurrent/stale changes must fail. */
    GygConfiguration save(GygConfiguration configuration, long expectedVersion);
}
