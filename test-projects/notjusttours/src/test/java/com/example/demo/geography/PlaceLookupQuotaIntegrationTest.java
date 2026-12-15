package com.example.demo.geography;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.geography.internal.external.GooglePlacesClient;
import com.example.demo.geography.internal.external.PlaceBounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pins the OWNER'S COST RULE down (2026-08-25): the per-minute limit counts ONLY searches that
 * actually reach Google — a request satisfied by the database costs nothing and therefore burns
 * nothing, however many a guest fires. Runs with the per-client window squeezed to 1 so a single
 * Google hit exhausts it.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
@TestPropertySource(properties = "geography.places.searches-per-minute-per-client=1")
@Transactional
class PlaceLookupQuotaIntegrationTest {

    @TestConfiguration
    static class FakeGoogleConfig {
        @Bean
        @Primary
        FakeGoogle fakeGooglePlacesClient() {
            return new FakeGoogle();
        }
    }

    static class FakeGoogle implements GooglePlacesClient {
        int autocompleteCalls;

        @Override
        public boolean configured() {
            return true;
        }

        @Override
        public List<Suggestion> autocomplete(String input, PlaceBounds bounds) {
            autocompleteCalls++;
            return List.of(new Suggestion("g-" + autocompleteCalls, "Suggested Hotel " + autocompleteCalls,
                    null, List.of("hotel")));
        }

        @Override
        public Optional<PlaceDetails> details(String placeId) {
            return Optional.empty();
        }
    }

    @org.junit.jupiter.api.BeforeEach
    void resetFake() {
        google.autocompleteCalls = 0; // the bean outlives a test method; the quota guard's windows do too,
        // which is why every test uses its own client keys
    }

    @Autowired CountryUseCase countries;
    @Autowired CityUseCase cities;
    @Autowired AreaUseCase areas;
    @Autowired LocationUseCase locations;
    @Autowired PlaceLookupUseCase lookup;
    @Autowired FakeGoogle google;

    private static com.example.demo.shared.domain.i18n.Translated<String> name(String english) {
        return new com.example.demo.shared.domain.i18n.Translated<>(
                Map.of(com.example.demo.language.Language.ENGLISH, english));
    }

    private void seedCatalog() {
        UUID countryId = countries.create(new CountryUseCase.Create("EG", name("Egypt"), null, "seed"));
        countries.changeState(new CountryUseCase.ChangeState(countryId, true));
        UUID cityId = cities.create(new CityUseCase.Create(countryId, name("Hurghada"), 0, "Africa/Cairo",
                Polygon.box(27.0, 33.0, 27.5, 33.9), null, "seed"));
        cities.changeState(new CityUseCase.ChangeState(cityId, true));
        UUID areaId = areas.create(new AreaUseCase.Create(cityId, "El Gouna", 0,
                Polygon.box(27.3, 33.6, 27.45, 33.7), "seed"));
        areas.changeState(new AreaUseCase.ChangeState(areaId, true));
        for (String label : List.of("Sea Hotel Alpha", "Sea Hotel Beta", "Sea Hotel Gamma")) {
            UUID id = locations.create(new LocationUseCase.Create(areaId, name(label), LocationType.HOTEL,
                    null, null, null, null, "seed"));
            locations.changeState(new LocationUseCase.ChangeState(id, true));
        }
    }

    private static PlaceSearch hotels(String query) {
        return new PlaceSearch(PlaceSearch.Scope.HOTELS_ONLY, null, query);
    }

    @Test
    void databaseOnlySearchesNeverBurnTheWindow() {
        seedCatalog();

        // the window allows ONE Google call — hammer the catalog-satisfied search far past that first
        List<PlaceView> catalogAnswer = List.of();
        for (int i = 0; i < 10; i++) {
            catalogAnswer = lookup.search(hotels("sea hotel"), 20, "guest-ip");
        }
        assertThat(catalogAnswer).hasSize(3);
        assertThat(google.autocompleteCalls).isZero();

        // the window is untouched: the SAME client's first Google-needing search still goes through
        List<PlaceView> withSuggestion = lookup.search(hotels("steigenberger"), 20, "guest-ip");
        assertThat(google.autocompleteCalls).isEqualTo(1);
        assertThat(withSuggestion).anyMatch(p -> p.ref() != null);
    }

    @Test
    void aGoogleHitSpendsTheWindow_andTheClientDegradesToCatalogOnly() {
        seedCatalog();

        lookup.search(hotels("steigenberger"), 20, "greedy-ip"); // spends the single permit
        List<PlaceView> second = lookup.search(hotels("steigenberger"), 20, "greedy-ip");

        assertThat(google.autocompleteCalls).isEqualTo(1); // second attempt never reached Google
        assertThat(second).isEmpty(); // catalog has no match — and that is all this client gets now

        // another traveller (another IP) is unaffected
        lookup.search(hotels("steigenberger"), 20, "other-ip");
        assertThat(google.autocompleteCalls).isEqualTo(2);
    }
}
