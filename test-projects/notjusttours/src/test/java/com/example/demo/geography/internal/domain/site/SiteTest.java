package com.example.demo.geography.internal.domain.site;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.geography.Activity;
import com.example.demo.geography.Sea;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for the {@link Site} aggregate and its {@link Coordinates} value object. */
class SiteTest {

    private static Translated<String> name() {
        return new Translated<>(Map.of(Language.ENGLISH, "Ras Mohammed"));
    }

    @Test
    void coordinatesRejectOutOfRangeValues() {
        assertThatThrownBy(() -> new Coordinates(91, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Coordinates(0, 181)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Coordinates(27.7, 34.2).lat()).isEqualTo(27.7);
    }

    @Test
    void addDeduplicatesActivitiesAndStartsInactive() {
        Site site = Site.add(java.util.UUID.randomUUID(), name(), Sea.RED_SEA,
                Set.copyOf(List.of(Activity.DIVE, Activity.SNORKELING)), new Coordinates(27.7, 34.2), "ras-mohammed", "t");

        assertThat(site.isActive()).isFalse();
        assertThat(site.activities()).containsExactlyInAnyOrder(Activity.DIVE, Activity.SNORKELING);
        assertThat(site.sea()).isEqualTo(Sea.RED_SEA);
    }

    @Test
    void activateAndDeactivateAreIdempotent() {
        Site site = Site.add(java.util.UUID.randomUUID(), name(), Sea.RED_SEA, Set.of(),
                new Coordinates(27.7, 34.2), "ras-mohammed", "t");

        site.activate();
        site.activate();
        assertThat(site.isActive()).isTrue();
        site.deactivate();
        assertThat(site.isActive()).isFalse();
    }
}
