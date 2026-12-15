package com.example.demo.geography;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.inputs.Email;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web tests for the area admin API over {@code /api/admin/areas}: gating, the create/patch/fetch flow
 * under a city, and the list filtered by city (id and slug). Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AreaAdminControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    CountryUseCase countryUseCase;

    @Autowired
    CityUseCase cityUseCase;

    @Autowired
    GeographyQueries geography;

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("admin@example.com"), "Admin", role, null, false));
    }

    private <B extends org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<B>> B asAdmin(B b) {
        return b.header("Authorization", "Bearer " + tokenFor(Role.ADMIN))
                .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                .header("X-XSRF-TOKEN", "test-csrf");
    }

    private UUID cairoCity() {
        UUID countryId = countryUseCase.create(new CountryUseCase.Create(
                "EG", new Translated<>(Map.of(Language.ENGLISH, "Egypt")), null, "tester"));
        return cityUseCase.create(new CityUseCase.Create(
                countryId, new Translated<>(Map.of(Language.ENGLISH, "Cairo")), 0, "Africa/Cairo",
                Polygon.box(27.0, 33.0, 27.5, 33.9), null, "tester"));
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/areas").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void createsUpdatesAndFetchesAnArea() throws Exception {
        UUID cityId = cairoCity();
        UUID areaId = createArea(cityId, "Downtown");

        // Detail nests the parent city + country summaries.
        mockMvc.perform(get("/api/admin/areas/" + areaId).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city.id").value(cityId.toString()))
                .andExpect(jsonPath("$.country.slug").value("egypt"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.name").value("Downtown"));

        mockMvc.perform(get("/api/admin/areas/" + areaId + "?view=summary")
                        .header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cityId").value(cityId.toString()))
                .andExpect(jsonPath("$.city").doesNotExist());

        mockMvc.perform(asAdmin(patch("/api/admin/areas/" + areaId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":true}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/areas/" + areaId).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void listFiltersByCityIdAndSlug() throws Exception {
        UUID cityId = cairoCity();
        String citySlug = geography.city(cityId).orElseThrow().slug();
        createArea(cityId, "Downtown");
        String adminAuth = "Bearer " + tokenFor(Role.ADMIN);

        mockMvc.perform(get("/api/admin/areas?cityId=" + cityId).header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/admin/areas?citySlug=" + citySlug).header("Authorization", adminAuth))
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/admin/areas?citySlug=nope").header("Authorization", adminAuth))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void redrawsTheAreaPolygonInsideTheCityOnly() throws Exception {
        UUID cityId = cairoCity(); // city box (27.0,33.0)–(27.5,33.9)
        UUID areaId = createArea(cityId, "Downtown");

        mockMvc.perform(asAdmin(put("/api/admin/areas/" + areaId + "/polygon"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ring\":[{\"lat\":27.3,\"lng\":33.3},{\"lat\":27.4,\"lng\":33.3},"
                                + "{\"lat\":27.4,\"lng\":33.4},{\"lat\":27.3,\"lng\":33.4}]}"))
                .andExpect(status().isNoContent());

        // a redraw outside the city polygon is refused
        mockMvc.perform(asAdmin(put("/api/admin/areas/" + areaId + "/polygon"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ring\":[{\"lat\":28.0,\"lng\":34.0},{\"lat\":28.5,\"lng\":34.0},"
                                + "{\"lat\":28.5,\"lng\":34.5},{\"lat\":28.0,\"lng\":34.5}]}"))
                .andExpect(status().isBadRequest());
    }

    private UUID createArea(UUID cityId, String name) throws Exception {
        // GEO REFACTOR: the polygon is required on create — the NOT-NULL rule lives in Java.
        String polygonJson = "{\"ring\":[{\"lat\":27.1,\"lng\":33.1},{\"lat\":27.2,\"lng\":33.1},"
                + "{\"lat\":27.2,\"lng\":33.2},{\"lat\":27.1,\"lng\":33.2}]}";
        MvcResult result = mockMvc.perform(asAdmin(post("/api/admin/areas"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cityId\":\"" + cityId + "\",\"name\":\"" + name
                                + "\",\"polygon\":" + polygonJson + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }
}
