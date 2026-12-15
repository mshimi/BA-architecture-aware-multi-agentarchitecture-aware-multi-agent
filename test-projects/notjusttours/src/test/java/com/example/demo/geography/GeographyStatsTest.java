package com.example.demo.geography;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.inputs.Email;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The geography admin dashboard stats: total / active / inactive counts per level (country â†’ city â†’ area â†’
 * location, plus site), with the has-children levels also returning the filtered child counts. Verified against a
 * known seeded hierarchy at both the {@link GeographyQueries} level and the {@code /stats} endpoints.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GeographyStatsTest {

    @Autowired
    GeographyQueries queries;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    CountryUseCase countryUseCase;
    @Autowired
    CityUseCase cityUseCase;
    @Autowired
    AreaUseCase areaUseCase;
    @Autowired
    LocationUseCase locationUseCase;
    @Autowired
    SiteUseCase siteUseCase;

    private UUID egypt;
    private UUID hurghada;
    private UUID sekala;

    @Test
    void statsCountEachLevelWithFilteredChildren() {
        seedHierarchy();

        // Countries: 2 total (Egypt active, Greece inactive); filtered by Egypt â†’ its cities.
        assertThat(queries.countryStats(null).countries()).isEqualTo(new Counts(2, 1, 1));
        assertThat(queries.countryStats(null).cities()).isNull();
        assertThat(queries.countryStats(egypt).cities()).isEqualTo(new Counts(2, 1, 1));

        // Cities: 2 (Hurghada active, Cairo inactive); filtered by Hurghada â†’ its areas.
        assertThat(queries.cityStats(null).cities()).isEqualTo(new Counts(2, 1, 1));
        assertThat(queries.cityStats(null).areas()).isNull();
        assertThat(queries.cityStats(hurghada).areas()).isEqualTo(new Counts(2, 1, 1));

        // Areas: 2 (Sekala active, Dahar inactive); filtered by Sekala â†’ its locations.
        assertThat(queries.areaStats(null).areas()).isEqualTo(new Counts(2, 1, 1));
        assertThat(queries.areaStats(sekala).locations()).isEqualTo(new Counts(2, 1, 1));

        // Locations (leaf): global 3 (2 under Sekala + 1 under Dahar), scoped to Sekala â†’ 2.
        assertThat(queries.locationStats(null).locations()).isEqualTo(new Counts(3, 1, 2));
        assertThat(queries.locationStats(sekala).locations()).isEqualTo(new Counts(2, 1, 1));

        // Sites (leaf): global 3 (2 under Egypt + 1 under Greece), scoped to Egypt â†’ 2.
        assertThat(queries.siteStats(null).sites()).isEqualTo(new Counts(3, 1, 2));
        assertThat(queries.siteStats(egypt).sites()).isEqualTo(new Counts(2, 1, 1));
    }

    @Test
    void endpointsExposeTheStats() throws Exception {
        seedHierarchy();
        String admin = adminToken();

        mockMvc.perform(get("/api/admin/countries/stats").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.countries.total").value(2))
                .andExpect(jsonPath("$.countries.active").value(1))
                .andExpect(jsonPath("$.cities").doesNotExist()); // no child block without a filter

        mockMvc.perform(get("/api/admin/countries/stats").param("countryId", egypt.toString())
                        .header("Authorization", admin))
                .andExpect(jsonPath("$.cities.total").value(2));

        mockMvc.perform(get("/api/admin/cities/stats").param("cityId", hurghada.toString())
                        .header("Authorization", admin))
                .andExpect(jsonPath("$.areas.total").value(2));

        mockMvc.perform(get("/api/admin/locations/stats").header("Authorization", admin))
                .andExpect(jsonPath("$.locations.total").value(3));

        mockMvc.perform(get("/api/admin/sites/stats").param("countryId", egypt.toString())
                        .header("Authorization", admin))
                .andExpect(jsonPath("$.sites.total").value(2))
                .andExpect(jsonPath("$.sites.inactive").value(1));
    }

    /**
     * Egypt(active) with Hurghada(active)+Cairo(inactive); Hurghada with Sekala(active)+Dahar(inactive);
     * Sekala with hotel(active)+hotel(inactive); Dahar with one inactive location; Egypt with a reef(active)+
     * wreck(inactive) site. Greece(inactive) with one inactive site.
     */
    private void seedHierarchy() {
        egypt = country("EG", "Egypt", true);
        UUID greece = country("GR", "Greece", false);

        hurghada = city(egypt, "Hurghada", true);
        city(egypt, "Cairo", false);

        sekala = area(hurghada, "Sekala", true);
        UUID dahar = area(hurghada, "Dahar", false);

        location(sekala, "Grand Hotel", true);
        location(sekala, "Beach Resort", false);
        location(dahar, "Old Souk", false);

        site(egypt, "Reef One", true);
        site(egypt, "Wreck One", false);
        site(greece, "Blue Cave", false);
    }

    private UUID country(String iso, String name, boolean active) {
        UUID id = countryUseCase.create(new CountryUseCase.Create(
                iso, new Translated<>(Map.of(Language.ENGLISH, name)), null, "test"));
        if (active) {
            countryUseCase.changeState(new CountryUseCase.ChangeState(id, true));
        }
        return id;
    }

    // City outlines may not overlap, nor sibling areas — each fixture gets its own latitude band.
    private int cityCount = 0;
    private int areaCount = 0;

    private UUID city(UUID countryId, String name, boolean active) {
        double latMin = 27.0 + cityCount++;
        UUID id = cityUseCase.create(new CityUseCase.Create(
                countryId, new Translated<>(Map.of(Language.ENGLISH, name)), 0, "Africa/Cairo",
                Polygon.box(latMin, 33.0, latMin + 0.5, 33.9), null, "test"));
        if (active) {
            cityUseCase.changeState(new CityUseCase.ChangeState(id, true));
        }
        return id;
    }

    /** Only the FIRST city gets areas here — the bands stay inside its 27.0–27.5 box. */
    private UUID area(UUID cityId, String name, boolean active) {
        double latMin = 27.1 + 0.2 * areaCount++;
        UUID id = areaUseCase.create(new AreaUseCase.Create(cityId, name, 0,
                Polygon.box(latMin, 33.1, latMin + 0.1, 33.2), "test"));
        if (active) {
            areaUseCase.changeState(new AreaUseCase.ChangeState(id, true));
        }
        return id;
    }

    private UUID location(UUID areaId, String name, boolean active) {
        UUID id = locationUseCase.create(new LocationUseCase.Create(
                areaId, new Translated<>(Map.of(Language.ENGLISH, name)), LocationType.HOTEL,
                null, null, null, null, "test"));
        if (active) {
            locationUseCase.changeState(new LocationUseCase.ChangeState(id, true));
        }
        return id;
    }

    private UUID site(UUID countryId, String name, boolean active) {
        UUID id = siteUseCase.create(new SiteUseCase.Create(
                countryId, new Translated<>(Map.of(Language.ENGLISH, name)), Sea.RED_SEA, Set.of(), 0.0, 0.0, "test"));
        if (active) {
            siteUseCase.changeState(new SiteUseCase.ChangeState(id, true));
        }
        return id;
    }

    private String adminToken() {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("admin@example.com"), "A", Role.ADMIN, null, false));
    }
}
