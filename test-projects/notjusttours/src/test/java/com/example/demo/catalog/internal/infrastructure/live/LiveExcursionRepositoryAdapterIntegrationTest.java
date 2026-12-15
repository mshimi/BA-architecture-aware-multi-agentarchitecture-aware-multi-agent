package com.example.demo.catalog.internal.infrastructure.live;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Confirms the real {@link LiveExcursionRepository} adapter is wired and its live lookup runs against the
 * database — the derived {@code findByExcursionIdAndState} query executes and returns empty for an unknown
 * excursion. (A save/round-trip test lands once the recompute builds and persists a live row.)
 */
@SpringBootTest
class LiveExcursionRepositoryAdapterIntegrationTest {

    @Autowired
    LiveExcursionRepository repository;

    @Test
    void findLiveReturnsEmptyForAnUnknownExcursion() {
        assertThat(repository.findLive(UUID.randomUUID())).isEmpty();
    }
}
