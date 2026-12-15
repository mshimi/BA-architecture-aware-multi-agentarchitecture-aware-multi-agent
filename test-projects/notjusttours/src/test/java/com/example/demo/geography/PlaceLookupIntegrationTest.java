package com.example.demo.geography;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.geography.internal.external.GooglePlacesClient;
import com.example.demo.geography.internal.external.PlaceBounds;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for the Google-backed place lookup: the catalog-first threshold, the silent
 * fallback with {@code ref} suggestions, adoption on select (idempotent, ACTIVE, dynamically placed
 * in its area), and the no-drawn-ground guard. Google is a fake — these tests prove the orchestration,
 * not the wire client.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
@Transactional
class PlaceLookupIntegrationTest {

    @TestConfiguration
    static class FakeGoogleConfig {
        @Bean
        @Primary
        FakeGoogle fakeGooglePlacesClient() {
            return new FakeGoogle();
        }
    }

    /** A scriptable Google: set the next answers, count the calls. */
    static class FakeGoogle implements GooglePlacesClient {
        List<Suggestion> suggestions = new ArrayList<>();
        Map<String, PlaceDetails> details = new java.util.HashMap<>();
        int autocompleteCalls;
        int detailsCalls;

        @Override
        public boolean configured() {
            return true;
        }

        @Override
        public List<Suggestion> autocomplete(String input, PlaceBounds bounds) {
            autocompleteCalls++;
            return List.copyOf(suggestions);
        }

        @Override
        public Optional<PlaceDetails> details(String placeId) {
            detailsCalls++;
            return Optional.ofNullable(details.get(placeId));
        }
    }

    @Autowired CountryUseCase countries;
    @Autowired CityUseCase cities;
    @Autowired AreaUseCase areas;
    @Autowired LocationUseCase locations;
    @Autowired PlaceLookupUseCase lookup;
    @Autowired GeographyQueries queries;
    @Autowired FakeGoogle google;

    private UUID areaId;

    @BeforeEach
    void resetFake() {
        google.suggestions.clear();
        google.details.clear();
        google.autocompleteCalls = 0;
        google.detailsCalls = 0;
    }

    private static Translated<String> name(String english) {
        return new Translated<>(Map.of(Language.ENGLISH, english, Language.GERMAN, english));
    }

    /** Hurghada with a drawn box and one drawn area inside it; returns the area id. */
    private UUID seedHurghada() {
        UUID countryId = countries.create(new CountryUseCase.Create("EG", name("Egypt"), null, "seed"));
        countries.changeState(new CountryUseCase.ChangeState(countryId, true));
        UUID cityId = cities.create(new CityUseCase.Create(countryId, name("Hurghada"), 0, "Africa/Cairo",
                Polygon.box(27.0, 33.0, 27.5, 33.9), null, "seed"));
        cities.changeState(new CityUseCase.ChangeState(cityId, true));
        areaId = areas.create(new AreaUseCase.Create(cityId, "El Gouna", 0,
                Polygon.box(27.3, 33.6, 27.45, 33.7), "seed"));
        areas.changeState(new AreaUseCase.ChangeState(areaId, true));
        return areaId;
    }

    private void seedHotel(String label) {
        UUID id = locations.create(new LocationUseCase.Create(areaId, name(label), LocationType.HOTEL,
                null, null, null, null, "seed"));
        locations.changeState(new LocationUseCase.ChangeState(id, true));
    }

    private static PlaceSearch hotels(String query) {
        return new PlaceSearch(PlaceSearch.Scope.HOTELS_ONLY, null, query);
    }

    @Test
    void enoughCatalogHitsMeanGoogleIsNeverAsked() {
        seedHurghada();
        seedHotel("Sea Hotel Alpha");
        seedHotel("Sea Hotel Beta");
        seedHotel("Sea Hotel Gamma");
        google.suggestions.add(new GooglePlacesClient.Suggestion("g9", "Sea Hotel Delta", null, List.of("hotel")));

        List<PlaceView> result = lookup.search(hotels("sea hotel"), 20, "client-a");

        assertThat(result).hasSize(3).allMatch(p -> p.ref() == null && p.id() != null);
        assertThat(google.autocompleteCalls).isZero();
    }

    @Test
    void tooFewHitsBringGoogleSuggestionsWithRefsAndNoIds() {
        seedHurghada();
        google.suggestions.add(new GooglePlacesClient.Suggestion(
                "g1", "Steigenberger Aqua Magic", "Hurghada, Egypt", List.of("lodging", "hotel")));

        List<PlaceView> result = lookup.search(hotels("steigenberger"), 20, "client-b");

        assertThat(google.autocompleteCalls).isEqualTo(1);
        assertThat(result).hasSize(1);
        PlaceView suggested = result.getFirst();
        assertThat(suggested.id()).isNull();
        assertThat(suggested.ref()).isEqualTo("g1");
        assertThat(suggested.enName()).isEqualTo("Steigenberger Aqua Magic");
        assertThat(suggested.locationType()).isEqualTo(LocationType.HOTEL);
    }

    @Test
    void selectingASuggestionAdoptsItAsOurActiveLocationInsideItsArea() {
        UUID elGouna = seedHurghada();
        google.suggestions.add(new GooglePlacesClient.Suggestion(
                "g1", "Casa Cook El Gouna", "El Gouna, Egypt", List.of("lodging", "hotel")));
        // the pin lies inside the El Gouna area polygon — the dynamic rule must place it there
        google.details.put("g1", new GooglePlacesClient.PlaceDetails(
                "g1", 27.42, 33.66, List.of("lodging", "hotel"), "Kite Center Street, El Gouna"));

        lookup.search(hotels("casa cook"), 20, "client-c"); // fills the suggestion-name memory

        PlaceView adopted = lookup.select(new PlaceLookupUseCase.Select("g1", null, "client-c"));

        assertThat(adopted.id()).isNotNull();
        assertThat(adopted.ref()).isNull();
        assertThat(adopted.enName()).isEqualTo("Casa Cook El Gouna");
        assertThat(adopted.areaId()).isEqualTo(elGouna);
        assertThat(adopted.cityId()).isNotNull();

        // adopted = ours, ACTIVE, findable through the ordinary read side with the same resolved area
        LocationView.Detail detail = queries.location(adopted.id()).orElseThrow();
        assertThat(detail.active()).isTrue();
        assertThat(detail.area()).isNotNull();
        assertThat(detail.area().id()).isEqualTo(elGouna);
        assertThat(queries.locationSummary(adopted.id()).orElseThrow().areaId()).isEqualTo(elGouna);

        // idempotent: the same ref resolves to the same location, no second adoption
        PlaceView again = lookup.select(new PlaceLookupUseCase.Select("g1", null, "client-c"));
        assertThat(again.id()).isEqualTo(adopted.id());
        assertThat(google.detailsCalls).isEqualTo(1);
    }

    @Test
    void anAdoptedPlaceIsNotSuggestedAgain() {
        seedHurghada();
        google.suggestions.add(new GooglePlacesClient.Suggestion(
                "g1", "Casa Cook El Gouna", null, List.of("hotel")));
        google.details.put("g1", new GooglePlacesClient.PlaceDetails(
                "g1", 27.42, 33.66, List.of("hotel"), null));
        lookup.search(hotels("casa cook"), 20, "client-d");
        lookup.select(new PlaceLookupUseCase.Select("g1", null, "client-d"));

        List<PlaceView> result = lookup.search(hotels("casa cook"), 20, "client-d");

        // one catalog row (with an id), and the g1 suggestion is filtered as already adopted
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().id()).isNotNull();
        assertThat(result.getFirst().ref()).isNull();
    }

    @Test
    void theTypeFilterBindsGoogleSuggestionsToo() {
        seedHurghada();
        google.suggestions.add(new GooglePlacesClient.Suggestion(
                "g-mall", "Senzo Mall", "Hurghada", List.of("shopping_mall")));
        google.suggestions.add(new GooglePlacesClient.Suggestion(
                "g-hotel", "Senzo Beach Hotel", "Hurghada", List.of("lodging", "hotel")));

        // the excursion hotel picker's exact shape: HOTELS_ONLY + locationTypes=HOTEL
        List<PlaceView> result = lookup.search(new PlaceSearch(
                PlaceSearch.Scope.HOTELS_ONLY, java.util.Set.of(LocationType.HOTEL), "senzo"), 20, "client-t");

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().ref()).isEqualTo("g-hotel");
        assertThat(result.getFirst().locationType()).isEqualTo(LocationType.HOTEL);

        // without the filter, the mall may appear — the caller decides, not Google
        List<PlaceView> unfiltered = lookup.search(hotels("senzo"), 20, "client-t2");
        assertThat(unfiltered).extracting(PlaceView::ref).containsExactlyInAnyOrder("g-mall", "g-hotel");
    }

    @Test
    void aHandMadeRowWithTheSameNameSuppressesTheGoogleCopy() {
        seedHurghada();
        UUID handMade = locations.create(new LocationUseCase.Create(areaId,
                name("Sheraton Miramar Resort El Gouna"), LocationType.HOTEL, null, null, null, null, "seed"));
        locations.changeState(new LocationUseCase.ChangeState(handMade, true));
        google.suggestions.add(new GooglePlacesClient.Suggestion(
                "g-sher", "Sheraton Miramar Resort El Gouna", "El Gouna", List.of("hotel")));

        List<PlaceView> result = lookup.search(hotels("sheraton miramar"), 20, "client-n");

        // catalog row shows; Google's copy of the SAME name does not appear beside it
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().id()).isEqualTo(handMade);
        assertThat(result.getFirst().ref()).isNull();
    }

    @Test
    void selectingConvergesOntoAHandMadeRowInsteadOfDuplicating() {
        UUID elGouna = seedHurghada();
        UUID handMade = locations.create(new LocationUseCase.Create(areaId,
                name("Sheraton Miramar Resort El Gouna"), LocationType.HOTEL, null, null, null, null, "seed"));
        locations.changeState(new LocationUseCase.ChangeState(handMade, true));
        google.details.put("g-sher", new GooglePlacesClient.PlaceDetails(
                "g-sher", 27.40, 33.68, List.of("hotel"), "El Gouna, Red Sea"));

        PlaceView adopted = lookup.select(
                new PlaceLookupUseCase.Select("g-sher", "Sheraton Miramar Resort El Gouna", "client-o"));

        // the SAME row, now carrying the Google identity and the backfilled pin
        assertThat(adopted.id()).isEqualTo(handMade);
        assertThat(adopted.areaId()).isEqualTo(elGouna);
        LocationView.Detail detail = queries.location(handMade).orElseThrow();
        assertThat(detail.latitude()).isEqualTo(27.40);
        assertThat(detail.address()).isEqualTo("El Gouna, Red Sea");

        // and the identity sticks: the ref now resolves through the google id path
        assertThat(lookup.select(new PlaceLookupUseCase.Select("g-sher", null, "client-o")).id())
                .isEqualTo(handMade);
    }

    @Test
    void aFarAwayNamesakeIsNotConvergedOnto() {
        seedHurghada();
        // same name, but its own pin is ~100 km away — a namesake, not the same place
        UUID namesake = locations.create(new LocationUseCase.Create(areaId,
                name("Palm Beach Resort"), LocationType.HOTEL, 26.5, 34.0, null, null, "seed"));
        locations.changeState(new LocationUseCase.ChangeState(namesake, true));
        google.details.put("g-palm", new GooglePlacesClient.PlaceDetails(
                "g-palm", 27.40, 33.68, List.of("hotel"), null));

        PlaceView adopted = lookup.select(new PlaceLookupUseCase.Select("g-palm", "Palm Beach Resort", "client-p"));

        assertThat(adopted.id()).isNotEqualTo(namesake); // a NEW location — the namesake is untouched
        assertThat(queries.location(namesake).orElseThrow().latitude()).isEqualTo(26.5);
    }

    @Test
    void anUnknownRefIsRefused() {
        seedHurghada();
        assertThatThrownBy(() -> lookup.select(new PlaceLookupUseCase.Select("nope", "Some Hotel", "client-e")))
                .isInstanceOf(GeographyException.PlaceRefUnknown.class);
        assertThat(google.detailsCalls).isEqualTo(1); // it asked, Google had nothing
    }

    @Test
    void theFallbackNameCarriesASelectWhoseSuggestionExpired() {
        UUID elGouna = seedHurghada();
        // no prior search — the server has no remembered name; the client supplies what it displayed
        google.details.put("g2", new GooglePlacesClient.PlaceDetails(
                "g2", 27.35, 33.65, List.of("hotel"), null));

        PlaceView adopted = lookup.select(new PlaceLookupUseCase.Select("g2", "  Sheraton Miramar  ", "client-f"));

        assertThat(adopted.enName()).isEqualTo("Sheraton Miramar");
        assertThat(adopted.areaId()).isEqualTo(elGouna);
    }

    @Test
    void withoutDrawnGroundGoogleStaysOut() {
        // no cities at all → no bounds rectangle → the fallback never fires
        google.suggestions.add(new GooglePlacesClient.Suggestion("g1", "Somewhere", null, List.of("hotel")));

        List<PlaceView> result = lookup.search(hotels("somewhere"), 20, "client-g");

        assertThat(result).isEmpty();
        assertThat(google.autocompleteCalls).isZero();
    }
}
