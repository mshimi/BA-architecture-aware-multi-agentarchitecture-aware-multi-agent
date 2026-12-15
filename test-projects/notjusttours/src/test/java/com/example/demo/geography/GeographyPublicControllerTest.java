package com.example.demo.geography;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web tests for {@code /api/public/places}: the open search (unauthenticated), the select endpoint's
 * CSRF posture and its 404 for an unredeemable ref (Google is unconfigured here — blank key — so the
 * whole lookup is catalog-only, exactly the degraded mode production falls back to).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GeographyPublicControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    CountryUseCase countryUseCase;

    @Autowired
    CityUseCase cityUseCase;

    @Autowired
    AreaUseCase areaUseCase;

    @Autowired
    LocationUseCase locationUseCase;

    private void seedActiveHotel() {
        UUID countryId = countryUseCase.create(new CountryUseCase.Create(
                "EG", new Translated<>(Map.of(Language.ENGLISH, "Egypt")), null, "tester"));
        countryUseCase.changeState(new CountryUseCase.ChangeState(countryId, true));
        UUID cityId = cityUseCase.create(new CityUseCase.Create(
                countryId, new Translated<>(Map.of(Language.ENGLISH, "Hurghada")), 0, "Africa/Cairo",
                Polygon.box(27.0, 33.0, 27.5, 33.9), null, "tester"));
        cityUseCase.changeState(new CityUseCase.ChangeState(cityId, true));
        UUID areaId = areaUseCase.create(new AreaUseCase.Create(cityId, "El Gouna", 0,
                Polygon.box(27.3, 33.6, 27.45, 33.7), "tester"));
        areaUseCase.changeState(new AreaUseCase.ChangeState(areaId, true));
        UUID locationId = locationUseCase.create(new LocationUseCase.Create(
                areaId, new Translated<>(Map.of(Language.ENGLISH, "Casa Cook")), LocationType.HOTEL,
                null, null, null, null, "tester"));
        locationUseCase.changeState(new LocationUseCase.ChangeState(locationId, true));
    }

    @Test
    void searchIsOpenAndAnswersCatalogRows() throws Exception {
        seedActiveHotel();
        mockMvc.perform(get("/api/public/places?scope=HOTELS_ONLY&q=casa"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kind").value("LOCATION"))
                .andExpect(jsonPath("$[0].displayName").value("Casa Cook"))
                .andExpect(jsonPath("$[0].id").isNotEmpty())
                .andExpect(jsonPath("$[0].areaName").value("El Gouna")) // the picker's context line
                .andExpect(jsonPath("$[0].ref").isEmpty());
    }

    @Test
    void selectNeedsTheCsrfDoubleSubmitLikeEveryPublicWrite() throws Exception {
        mockMvc.perform(post("/api/public/places/select")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ref\":\"g1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anUnredeemableRefIs404() throws Exception {
        mockMvc.perform(post("/api/public/places/select")
                        .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                        .header("X-XSRF-TOKEN", "test-csrf")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ref\":\"g-unknown\",\"name\":\"Some Hotel\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void aBlankRefIsRejectedByValidation() throws Exception {
        mockMvc.perform(post("/api/public/places/select")
                        .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                        .header("X-XSRF-TOKEN", "test-csrf")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ref\":\"\"}"))
                .andExpect(status().isBadRequest());
    }
}
