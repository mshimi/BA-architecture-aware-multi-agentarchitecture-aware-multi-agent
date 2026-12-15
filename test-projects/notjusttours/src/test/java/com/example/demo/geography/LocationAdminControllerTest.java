package com.example.demo.geography;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
 * Web tests for the location admin API over {@code /api/admin/locations}: gating, the create/patch/fetch
 * flow under an area (translated name + type), and the list filtered by area (id and slug) and by type.
 * Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LocationAdminControllerTest {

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

    private UUID downtownArea() {
        UUID countryId = countryUseCase.create(new CountryUseCase.Create(
                "EG", new Translated<>(Map.of(Language.ENGLISH, "Egypt")), null, "tester"));
        UUID cityId = cityUseCase.create(new CityUseCase.Create(
                countryId, new Translated<>(Map.of(Language.ENGLISH, "Cairo")), 0, "Africa/Cairo",
                Polygon.box(27.0, 33.0, 27.5, 33.9), null, "tester"));
        return areaUseCase.create(new AreaUseCase.Create(cityId, "Downtown", 0,
                Polygon.box(27.1, 33.1, 27.2, 33.2), "tester"));
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/locations").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void createsUpdatesAndFetchesALocation() throws Exception {
        UUID areaId = downtownArea();
        UUID id = createLocation(areaId, "{\"ENGLISH\":\"Nile Hotel\"}", "HOTEL");

        // Detail nests the parent area + city + country summaries.
        mockMvc.perform(get("/api/admin/locations/" + id).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.area.id").value(areaId.toString()))
                .andExpect(jsonPath("$.city.slug").value("cairo"))
                .andExpect(jsonPath("$.country.slug").value("egypt"))
                .andExpect(jsonPath("$.type").value("HOTEL"))
                .andExpect(jsonPath("$.name.ENGLISH").value("Nile Hotel"));

        mockMvc.perform(get("/api/admin/locations/" + id + "?view=summary")
                        .header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.areaId").value(areaId.toString()))
                .andExpect(jsonPath("$.area").doesNotExist());

        mockMvc.perform(asAdmin(patch("/api/admin/locations/" + id))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"RESTAURANT\",\"active\":true}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/locations/" + id).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(jsonPath("$.type").value("RESTAURANT"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void createsALocationWithCoordinatesAndContactDetails() throws Exception {
        UUID areaId = downtownArea();
        MvcResult created = mockMvc.perform(asAdmin(post("/api/admin/locations"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"areaId\":\"" + areaId + "\",\"name\":{\"ENGLISH\":\"Marina Hotel\"},"
                                + "\"type\":\"HOTEL\",\"latitude\":27.25,\"longitude\":33.81,"
                                + "\"address\":\"Corniche Rd\",\"phone\":\"+20 65 123\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(JsonPath.read(created.getResponse().getContentAsString(), "$.id"));

        mockMvc.perform(get("/api/admin/locations/" + id).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(27.25))
                .andExpect(jsonPath("$.longitude").value(33.81))
                .andExpect(jsonPath("$.address").value("Corniche Rd"))
                .andExpect(jsonPath("$.phone").value("+20 65 123"));
    }

    @Test
    void rejectsOutOfRangeCoordinates() throws Exception {
        UUID areaId = downtownArea();
        mockMvc.perform(asAdmin(post("/api/admin/locations"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"areaId\":\"" + areaId + "\",\"name\":{\"ENGLISH\":\"Off Map\"},"
                                + "\"type\":\"HOTEL\",\"latitude\":200,\"longitude\":33.81}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listFiltersByAreaAndType() throws Exception {
        UUID areaId = downtownArea();
        String areaSlug = geography.area(areaId).orElseThrow().slug();
        createLocation(areaId, "{\"ENGLISH\":\"Nile Hotel\"}", "HOTEL");
        createLocation(areaId, "{\"ENGLISH\":\"Cairo Airport\"}", "AIRPORT");
        String adminAuth = "Bearer " + tokenFor(Role.ADMIN);

        mockMvc.perform(get("/api/admin/locations?areaId=" + areaId).header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        mockMvc.perform(get("/api/admin/locations?areaSlug=" + areaSlug + "&type=HOTEL").header("Authorization", adminAuth))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("HOTEL"))
                .andExpect(jsonPath("$.items[0].areaId").value(areaId.toString())) // summary by default
                .andExpect(jsonPath("$.items[0].area").doesNotExist());

        // ?view=detail nests the area + city + country summaries in each list item.
        mockMvc.perform(get("/api/admin/locations?areaSlug=" + areaSlug + "&type=HOTEL&view=detail")
                        .header("Authorization", adminAuth))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].area.id").value(areaId.toString()))
                .andExpect(jsonPath("$.items[0].country.slug").value("egypt"));

        mockMvc.perform(get("/api/admin/locations?areaSlug=missing").header("Authorization", adminAuth))
                .andExpect(jsonPath("$.total").value(0));
    }

    private UUID createLocation(UUID areaId, String nameJson, String type) throws Exception {
        MvcResult result = mockMvc.perform(asAdmin(post("/api/admin/locations"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"areaId\":\"" + areaId + "\",\"name\":" + nameJson + ",\"type\":\"" + type + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }
}
