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
 * Web tests for the site admin API over {@code /api/admin/sites}: gating, the create/patch/fetch flow
 * under a country (sea + activities + coordinates), search filters (country / sea / activity), and
 * coordinate / enum validation. Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SiteAdminControllerTest {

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

    private UUID createSite(UUID countryId, String body) throws Exception {
        MvcResult result = mockMvc.perform(asAdmin(post("/api/admin/sites"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }

    private String rasMohammed(UUID countryId) {
        return "{\"countryId\":\"" + countryId + "\",\"name\":{\"ENGLISH\":\"Ras Mohammed\"},"
                + "\"sea\":\"RED_SEA\",\"activities\":[\"DIVE\",\"SNORKELING\"],\"lat\":27.7,\"lng\":34.2}";
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/sites").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void createsUpdatesAndFetchesASite() throws Exception {
        UUID countryId = egypt();
        UUID id = createSite(countryId, rasMohammed(countryId));

        mockMvc.perform(get("/api/admin/sites/" + id).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sea").value("RED_SEA"))
                .andExpect(jsonPath("$.activities").isArray())
                .andExpect(jsonPath("$.lat").value(27.7))
                .andExpect(jsonPath("$.country.slug").value("egypt"))   // detail nests the parent country
                .andExpect(jsonPath("$.name.ENGLISH").value("Ras Mohammed"));

        mockMvc.perform(asAdmin(patch("/api/admin/sites/" + id))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sea\":\"MEDITERRANEAN\",\"active\":true,\"lat\":31.2,\"lng\":29.9}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/admin/sites/" + id).header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(jsonPath("$.sea").value("MEDITERRANEAN"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.lat").value(31.2));
    }

    @Test
    void listFiltersByCountrySeaAndActivity() throws Exception {
        UUID countryId = egypt();
        String countrySlug = geography.country(countryId).orElseThrow().slug();
        createSite(countryId, rasMohammed(countryId));
        String adminAuth = "Bearer " + tokenFor(Role.ADMIN);

        mockMvc.perform(get("/api/admin/sites?countryId=" + countryId).header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].countryId").value(countryId.toString())) // summary by default
                .andExpect(jsonPath("$.items[0].country").doesNotExist());

        // ?view=detail nests the country summary in each list item.
        mockMvc.perform(get("/api/admin/sites?countryId=" + countryId + "&view=detail").header("Authorization", adminAuth))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].country.slug").value("egypt"));
        mockMvc.perform(get("/api/admin/sites?countrySlug=" + countrySlug + "&sea=RED_SEA").header("Authorization", adminAuth))
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/admin/sites?activity=DIVE").header("Authorization", adminAuth))
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/admin/sites?sea=ARABIAN_GULF").header("Authorization", adminAuth))
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get("/api/admin/sites?countrySlug=nope").header("Authorization", adminAuth))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void rejectsInvalidCoordinatesAndUnknownSea() throws Exception {
        UUID countryId = egypt();

        mockMvc.perform(asAdmin(post("/api/admin/sites"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"countryId\":\"" + countryId + "\",\"name\":{\"ENGLISH\":\"X\"},"
                                + "\"sea\":\"RED_SEA\",\"lat\":91,\"lng\":0}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(asAdmin(post("/api/admin/sites"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"countryId\":\"" + countryId + "\",\"name\":{\"ENGLISH\":\"X\"},"
                                + "\"sea\":\"OCEAN\",\"lat\":1,\"lng\":1}"))
                .andExpect(status().isBadRequest());
    }
}
