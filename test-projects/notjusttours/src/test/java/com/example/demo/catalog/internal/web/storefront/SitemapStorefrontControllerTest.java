package com.example.demo.catalog.internal.web.storefront;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.catalog.internal.external.GeographyGateway;
import com.example.demo.catalog.internal.queries.LiveExcursionQueries;
import com.example.demo.catalog.internal.queries.views.DestinationCount;
import com.example.demo.catalog.internal.queries.views.SitemapExcursion;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SitemapStorefrontControllerTest {
    private final LiveExcursionQueries queries = mock(LiveExcursionQueries.class);
    private final GeographyGateway geo = mock(GeographyGateway.class);
    private final StorefrontDestinationMapper mapper = new StorefrontDestinationMapper(geo);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
            new SitemapStorefrontController(queries, mapper),
            new DestinationsStorefrontController(queries, mapper)).build();

    @Test
    void sitemapExposesUrlIdentityAndSortedVisibleDestinations() throws Exception {
        var empty = city("zurich", true, 0);
        var live = city("athens", true, 3);
        var inactive = city("hidden", false, 1);
        var missing = new DestinationCount(UUID.randomUUID(), 1);
        when(queries.destinationDirectory()).thenReturn(List.of(empty, live, inactive, missing));
        when(queries.sitemapExcursions()).thenReturn(List.of(
                new SitemapExcursion("sunset-cruise", Instant.parse("2026-09-01T12:00:00Z"), List.of("en", "de"))));

        mvc.perform(get("/api/public/sitemap"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.excursions.length()").value(1))
                .andExpect(jsonPath("$.excursions[0].slug").value("sunset-cruise"))
                .andExpect(jsonPath("$.excursions[0].lastModified").value("2026-09-01T12:00:00Z"))
                .andExpect(jsonPath("$.excursions[0].locales[0]").value("en"))
                .andExpect(jsonPath("$.excursions[0].locales[1]").value("de"))
                .andExpect(jsonPath("$.excursions[0].price").doesNotExist())
                .andExpect(jsonPath("$.destinations.length()").value(2))
                .andExpect(jsonPath("$.destinations[0]").value("athens"))
                .andExpect(jsonPath("$.destinations[1]").value("zurich"));
    }

    @Test
    void destinationResolvesWithNoLiveInventoryAndRejectsHiddenOrUnknownSlugs() throws Exception {
        var empty = city("empty-city", true, 0);
        var hidden = city("hidden", false, 1);
        when(queries.destinationDirectory()).thenReturn(List.of(empty, hidden));
        mvc.perform(get("/api/public/destinations/empty-city"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("empty-city"))
                .andExpect(jsonPath("$.excursionCount").value(0));
        mvc.perform(get("/api/public/destinations/hidden")).andExpect(status().isNotFound());
        mvc.perform(get("/api/public/destinations/unknown")).andExpect(status().isNotFound());
    }

    private DestinationCount city(String slug, boolean active, int count) {
        UUID id = UUID.randomUUID();
        var name = new Translated<>(Map.of(Language.ENGLISH, slug));
        when(geo.city(id)).thenReturn(Optional.of(new GeographyGateway.CityDetailInfo(
                id, slug, name, active, null, null, null)));
        return new DestinationCount(id, count);
    }
}
