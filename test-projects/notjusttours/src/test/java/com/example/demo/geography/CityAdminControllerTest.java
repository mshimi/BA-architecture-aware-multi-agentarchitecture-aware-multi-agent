package com.example.demo.geography;

import com.example.demo.media.TestImages;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web tests for {@link com.example.demo.geography.internal.web.CityAdminController} over
 * {@code /api/admin/cities}: admin gating, the create/patch/fetch flow under a country, the paged list
 * filtered by country (id and slug), and cover-image upload/delete. Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CityAdminControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    CountryUseCase countryUseCase;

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

    private UUID egypt() {
        return countryUseCase.create(new CountryUseCase.Create(
                "EG", new Translated<>(Map.of(Language.ENGLISH, "Egypt")), null, "tester"));
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/cities").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void createsUpdatesAndFetchesACity() throws Exception {
        UUID countryId = egypt();
        UUID cityId = createCity(countryId, "{\"ENGLISH\":\"Cairo\"}");

        // Detail nests the parent country summary.
        mockMvc.perform(get("/api/admin/cities/" + cityId).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.country.id").value(countryId.toString()))
                .andExpect(jsonPath("$.country.slug").value("egypt"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.name.ENGLISH").value("Cairo"));

        // Summary view omits the parent object.
        mockMvc.perform(get("/api/admin/cities/" + cityId + "?view=summary")
                        .header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.countryId").value(countryId.toString()))
                .andExpect(jsonPath("$.country").doesNotExist());

        mockMvc.perform(asAdmin(patch("/api/admin/cities/" + cityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/admin/cities/" + cityId).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void listFiltersByCountryIdAndSlug() throws Exception {
        UUID countryId = egypt();
        String countrySlug = geography.country(countryId).orElseThrow().slug();
        createCity(countryId, "{\"ENGLISH\":\"Cairo\"}");
        String adminAuth = "Bearer " + tokenFor(Role.ADMIN);

        mockMvc.perform(get("/api/admin/cities?countryId=" + countryId).header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].name.ENGLISH").value("Cairo"))
                .andExpect(jsonPath("$.items[0].countryId").value(countryId.toString())) // summary by default
                .andExpect(jsonPath("$.items[0].country").doesNotExist());

        // ?view=detail nests the parent country summary in each list item.
        mockMvc.perform(get("/api/admin/cities?countryId=" + countryId + "&view=detail")
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].country.slug").value("egypt"));

        mockMvc.perform(get("/api/admin/cities?countrySlug=" + countrySlug).header("Authorization", adminAuth))
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(get("/api/admin/cities?countrySlug=does-not-exist").header("Authorization", adminAuth))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void uploadsAndRemovesTheCoverImage() throws Exception {
        UUID cityId = createCity(egypt(), "{\"ENGLISH\":\"Luxor\"}");
        MockMultipartFile file = new MockMultipartFile("file", "c.png", "image/png", TestImages.PNG);
        String adminAuth = "Bearer " + tokenFor(Role.ADMIN);

        mockMvc.perform(asAdmin(multipart("/api/admin/cities/" + cityId + "/image").file(file)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/cities/" + cityId).header("Authorization", adminAuth))
                .andExpect(jsonPath("$.coverImageId").isNotEmpty());

        mockMvc.perform(asAdmin(delete("/api/admin/cities/" + cityId + "/image")))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/admin/cities/" + cityId).header("Authorization", adminAuth))
                .andExpect(jsonPath("$.coverImageId").doesNotExist());
    }

    @Test
    void redrawsTheCityPolygon() throws Exception {
        UUID cityId = createCity(egypt(), "{\"ENGLISH\":\"Cairo\"}");

        // a larger outline is accepted (no areas exist yet, so nothing can be orphaned)
        mockMvc.perform(asAdmin(put("/api/admin/cities/" + cityId + "/polygon"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ring\":[{\"lat\":26.5,\"lng\":32.5},{\"lat\":28.0,\"lng\":32.5},"
                                + "{\"lat\":28.0,\"lng\":34.5},{\"lat\":26.5,\"lng\":34.5}]}"))
                .andExpect(status().isNoContent());

        // a degenerate ring (two points) dies in the Polygon constructor at the door
        mockMvc.perform(asAdmin(put("/api/admin/cities/" + cityId + "/polygon"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ring\":[{\"lat\":27.0,\"lng\":33.0},{\"lat\":27.5,\"lng\":33.9}]}"))
                .andExpect(status().isBadRequest());
    }

    private UUID createCity(UUID countryId, String nameJson) throws Exception {
        // GEO REFACTOR: the polygon is required on create — the NOT-NULL rule lives in Java.
        String polygonJson = "{\"ring\":[{\"lat\":27.0,\"lng\":33.0},{\"lat\":27.5,\"lng\":33.0},"
                + "{\"lat\":27.5,\"lng\":33.9},{\"lat\":27.0,\"lng\":33.9}]}";
        MvcResult result = mockMvc.perform(asAdmin(post("/api/admin/cities"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"countryId\":\"" + countryId + "\",\"name\":" + nameJson
                                + ",\"polygon\":" + polygonJson + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }
}
