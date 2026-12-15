package com.example.demo.geography.internal.external;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.geography.internal.external.GooglePlacesClient.Suggestion;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for the Google-call brake: per-client window, global daily budget, suggestion memory. */
class PlacesQuotaGuardTest {

    private static PlacesProperties props(int perClient, int daily) {
        return new PlacesProperties("test-key", "https://places.googleapis.com", 3, perClient, daily);
    }

    @Test
    void thePerClientWindowCutsOffTheChattyClientOnly() {
        PlacesQuotaGuard guard = new PlacesQuotaGuard(props(2, 100));
        assertThat(guard.tryAcquire("1.1.1.1")).isTrue();
        assertThat(guard.tryAcquire("1.1.1.1")).isTrue();
        assertThat(guard.tryAcquire("1.1.1.1")).isFalse(); // over the minute window
        assertThat(guard.tryAcquire("2.2.2.2")).isTrue();  // another client is unaffected
    }

    @Test
    void theDailyBudgetStopsEveryone() {
        PlacesQuotaGuard guard = new PlacesQuotaGuard(props(100, 3));
        assertThat(guard.tryAcquire("a")).isTrue();
        assertThat(guard.tryAcquire("b")).isTrue();
        assertThat(guard.tryAcquire("c")).isTrue();
        assertThat(guard.tryAcquire("d")).isFalse(); // the purse is empty, whoever asks
    }

    @Test
    void deniedCallsBurnNothing() {
        PlacesQuotaGuard guard = new PlacesQuotaGuard(props(1, 2));
        assertThat(guard.tryAcquire("x")).isTrue();
        assertThat(guard.tryAcquire("x")).isFalse(); // client window hit — must NOT charge the daily purse
        assertThat(guard.tryAcquire("y")).isTrue();  // budget still has this one left
    }

    @Test
    void suggestionsAreRememberedForTheSelectStep() {
        PlacesQuotaGuard guard = new PlacesQuotaGuard(props(10, 10));
        Suggestion suggestion = new Suggestion("g1", "Steigenberger Aqua Magic", "Hurghada", List.of("hotel"));
        guard.remember(suggestion);
        assertThat(guard.recall("g1")).contains(suggestion);
        assertThat(guard.recall("unknown")).isEmpty();
    }
}
