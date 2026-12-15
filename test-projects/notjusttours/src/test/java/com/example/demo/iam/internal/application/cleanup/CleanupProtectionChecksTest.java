package com.example.demo.iam.internal.application.cleanup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.iam.UnverifiedAccountCleanupParticipant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CleanupProtectionChecksTest {

    private static final UUID ONE = UUID.randomUUID();
    private static final UUID TWO = UUID.randomUUID();
    private static final Set<UUID> IDS = Set.of(ONE, TWO);

    private final Map<String, UnverifiedAccountCleanupParticipant> modules =
            new LinkedHashMap<>();

    @BeforeEach
    void registerRequiredChecks() {
        for (String module : new String[] {
                "admin", "analytics", "cart", "credit", "customer", "favorites",
                "fulfilment", "media", "promocode", "pushnotification", "review", "support"
        }) {
            modules.put(module, participant(module));
        }
    }

    @Test
    void combinesReasonsAndReadsFreshResultsOnEveryCall() {
        when(modules.get("cart").blockingReasons(IDS)).thenReturn(
                Map.of(ONE, Set.of("ORDER_HISTORY"), TWO, Set.of()));
        when(modules.get("credit").blockingReasons(IDS)).thenReturn(
                Map.of(ONE, Set.of("CREDIT_HISTORY"), TWO, Set.of()));
        var checks = coordinator();
        assertThat(checks.blockingReasons(IDS)).isEqualTo(Map.of(
                ONE, Set.of("ORDER_HISTORY", "CREDIT_HISTORY"), TWO, Set.of()));

        when(modules.get("credit").blockingReasons(IDS)).thenReturn(
                Map.of(ONE, Set.of(), TWO, Set.of("PAYOUT_HISTORY")));
        assertThat(checks.blockingReasons(IDS)).isEqualTo(Map.of(
                ONE, Set.of("ORDER_HISTORY"), TWO, Set.of("PAYOUT_HISTORY")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "admin", "analytics", "cart", "credit", "customer", "favorites",
            "fulfilment", "media", "promocode", "pushnotification", "review", "support"
    })
    void refusesToRunWhenAnyRequiredModuleIsMissing(String module) {
        modules.remove(module);
        assertThatThrownBy(() -> coordinator().blockingReasons(IDS))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Required cleanup checks are missing")
                .hasMessageContaining(module);
        assertNoQueries();
    }

    @Test
    void rejectsDuplicateModuleRegistrationsBeforeQuerying() {
        var participants = new ArrayList<>(modules.values());
        participants.add(participant("cart"));
        var checks = new CleanupProtectionChecks(participants);
        assertThatThrownBy(() -> checks.blockingReasons(IDS))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Duplicate cleanup check");
        assertNoQueries();
    }

    @Test
    void rejectsInvalidModuleIdentifiers() {
        when(modules.get("cart").moduleId()).thenReturn(null);
        assertThatThrownBy(() -> coordinator().blockingReasons(IDS))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("invalid module identifier");
        assertNoQueries();
    }

    @Test
    void runsAdditionalRegisteredChecks() {
        var extra = participant("additional");
        when(extra.blockingReasons(IDS)).thenReturn(
                Map.of(ONE, Set.of("ADDITIONAL_HISTORY"), TWO, Set.of()));
        modules.put("additional", extra);
        assertThat(coordinator().blockingReasons(IDS)).isEqualTo(Map.of(
                ONE, Set.of("ADDITIONAL_HISTORY"), TWO, Set.of()));
    }

    @Test
    void propagatesLookupFailures() {
        var failure = new IllegalStateException("Database lookup failed");
        when(modules.get("credit").blockingReasons(IDS)).thenThrow(failure);
        assertThatThrownBy(() -> coordinator().blockingReasons(IDS)).isSameAs(failure);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "NULL_MAP", "MISSING_ACCOUNT", "EXTRA_ACCOUNT", "NULL_REASONS",
            "NULL_REASON", "BLANK_REASON", "INVALID_REASON"
    })
    void rejectsMalformedResults(String kind) {
        Map<UUID, Set<String>> result = new HashMap<>();
        result.put(ONE, Set.of());
        result.put(TWO, Set.of());
        switch (kind) {
            case "NULL_MAP" -> result = null;
            case "MISSING_ACCOUNT" -> result.remove(TWO);
            case "EXTRA_ACCOUNT" -> result.put(UUID.randomUUID(), Set.of());
            case "NULL_REASONS" -> result.put(ONE, null);
            case "NULL_REASON" -> result.put(ONE, Collections.singleton(null));
            case "BLANK_REASON" -> result.put(ONE, Set.of(""));
            case "INVALID_REASON" -> result.put(ONE, Set.of("Free-form personal information"));
            default -> throw new IllegalArgumentException(kind);
        }
        when(modules.get("support").blockingReasons(IDS)).thenReturn(result);
        assertThatThrownBy(() -> coordinator().blockingReasons(IDS))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void emptyBatchesDoNotQueryParticipants() {
        assertThat(coordinator().blockingReasons(Set.of())).isEmpty();
        assertNoQueries();
    }

    @Test
    void boundsBatchSizeBeforeQuerying() {
        Set<UUID> ids = IntStream.range(0, 1001)
                .mapToObj(index -> new UUID(0, index))
                .collect(Collectors.toSet());
        assertThatThrownBy(() -> coordinator().blockingReasons(ids))
                .isInstanceOf(IllegalArgumentException.class);
        assertNoQueries();
    }

    private CleanupProtectionChecks coordinator() {
        return new CleanupProtectionChecks(new ArrayList<>(modules.values()));
    }

    private void assertNoQueries() {
        modules.values().forEach(check -> verify(check, never()).blockingReasons(anySet()));
    }

    private UnverifiedAccountCleanupParticipant participant(String module) {
        var check = mock(UnverifiedAccountCleanupParticipant.class);
        when(check.moduleId()).thenReturn(module);
        when(check.blockingReasons(anySet())).thenAnswer(invocation -> {
            Set<UUID> ids = invocation.getArgument(0);
            Map<UUID, Set<String>> result = new HashMap<>();
            ids.forEach(id -> result.put(id, Set.of()));
            return result;
        });
        return check;
    }
}
