package com.example.demo.geography.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.geography.AreaView;
import com.example.demo.geography.CityView;
import com.example.demo.geography.CountryView;
import com.example.demo.geography.Polygon;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Unit tests for the hybrid location→area resolution: geometry first, stored fallback second. */
class LocationAncestryTest {

    private static final Translated<String> NAME = new Translated<>(Map.of(Language.ENGLISH, "x"));

    private static CountryView.Summary country() {
        return new CountryView.Summary(UUID.randomUUID(), "EG", "egypt", NAME);
    }

    private static CityView.Summary citySummary() {
        return new CityView.Summary(UUID.randomUUID(), UUID.randomUUID(), "hurghada", 0, NAME, "Africa/Cairo");
    }

    private static AreaView.Detail area(String slug, Polygon polygon) {
        return new AreaView.Detail(UUID.randomUUID(), slug, true, 0, slug, citySummary(), country(), polygon);
    }

    @Test
    void thePolygonContainingThePointWins_evenOverTheStoredArea() {
        AreaView.Detail elGouna = area("el-gouna", Polygon.box(27.3, 33.6, 27.5, 33.7));
        AreaView.Detail downtown = area("downtown", Polygon.box(27.1, 33.1, 27.2, 33.2));
        // the stored area says downtown, the pin says El Gouna — geometry is the truth
        AreaView.Detail resolved = LocationAncestry.area(27.4, 33.65, downtown.id(),
                List.of(downtown, elGouna));
        assertThat(resolved).isSameAs(elGouna);
    }

    @Test
    void theStoredAreaCarriesLegacyRows() {
        AreaView.Detail drawn = area("drawn", Polygon.box(27.3, 33.6, 27.5, 33.7));
        AreaView.Detail legacy = area("legacy", null);
        // no coordinates at all → stored fallback
        assertThat(LocationAncestry.area(null, null, legacy.id(), List.of(drawn, legacy))).isSameAs(legacy);
        // coordinates outside every polygon → stored fallback too
        assertThat(LocationAncestry.area(10.0, 10.0, legacy.id(), List.of(drawn, legacy))).isSameAs(legacy);
    }

    @Test
    void nothingResolvableMeansNull() {
        AreaView.Detail drawn = area("drawn", Polygon.box(27.3, 33.6, 27.5, 33.7));
        assertThat(LocationAncestry.area(10.0, 10.0, null, List.of(drawn))).isNull();
        assertThat(LocationAncestry.area(null, null, UUID.randomUUID(), List.of(drawn))).isNull();
    }

    @Test
    void aCityIsResolvedByItsOwnPolygonWhenNoAreaMatches() {
        CityView.Detail hurghada = new CityView.Detail(UUID.randomUUID(), "hurghada", true, 0, null, NAME,
                country(), "Africa/Cairo", Polygon.box(27.0, 33.0, 27.5, 33.9));
        CityView.Detail undrawn = new CityView.Detail(UUID.randomUUID(), "safaga", true, 0, null, NAME,
                country(), "Africa/Cairo", null);
        assertThat(LocationAncestry.city(27.2, 33.5, List.of(undrawn, hurghada))).isSameAs(hurghada);
        assertThat(LocationAncestry.city(10.0, 10.0, List.of(undrawn, hurghada))).isNull();
        assertThat(LocationAncestry.city(null, null, List.of(hurghada))).isNull();
    }
}
