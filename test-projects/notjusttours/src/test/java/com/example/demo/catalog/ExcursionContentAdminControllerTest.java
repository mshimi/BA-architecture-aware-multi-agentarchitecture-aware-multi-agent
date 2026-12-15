package com.example.demo.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.inputs.Email;
import jakarta.persistence.EntityManager;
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
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web tests for the admin content-edit API over {@code /api/admin/excursions/{id}/content}: each field edit
 * (verified through the read model), the title's optional re-slug (and slug conflict), unknown id, and payload
 * validation. Transactional (rolls back).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExcursionContentAdminControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("admin@example.com"), "Admin", role, null, false));
    }

    private String adminAuth() {
        return "Bearer " + tokenFor(Role.ADMIN);
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B asAdmin(B b) {
        return b.header("Authorization", adminAuth())
                .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                .header("X-XSRF-TOKEN", "test-csrf");
    }

    /** Persist an excursion with the given English title and return its id (looked up by derived slug). */
    private UUID seed(String englishTitle, String slug) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, englishTitle)),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug(slug).orElseThrow().id();
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        UUID id = seed("Sunset Felucca Cruise", "sunset-felucca-cruise");
        mockMvc.perform(patch("/api/admin/excursions/" + id + "/content/short-description")
                        .header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\":{\"ENGLISH\":\"x\"}}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void editsEveryContentFieldAndReadsItBack() throws Exception {
        UUID id = seed("Sunset Felucca Cruise", "sunset-felucca-cruise");

        asPatch(id, "short-description", "{\"value\":{\"ENGLISH\":\"A calm evening sail.\"}}");
        asPatch(id, "long-description", "{\"value\":{\"ENGLISH\":\"A leisurely two-hour felucca cruise.\"}}");
        asPatch(id, "meeting-point",
                "{\"description\":{\"ENGLISH\":\"Marina gate 3\"},\"address\":\"Sekala, Hurghada\"}");
        asPatch(id, "highlights", "{\"value\":[{\"ENGLISH\":\"Sunset views\"},{\"ENGLISH\":\"Tea on board\"}]}");
        asPatch(id, "itinerary",
                "{\"value\":[{\"title\":{\"ENGLISH\":\"Board\"},\"description\":{\"ENGLISH\":\"Meet the crew\"}}]}");

        em.flush(); // make the edits visible to the jOOQ read below (single test tx)
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shortDescription.ENGLISH").value("A calm evening sail."))
                .andExpect(jsonPath("$.longDescription.ENGLISH").value("A leisurely two-hour felucca cruise."))
                .andExpect(jsonPath("$.meetingPointDescription.ENGLISH").value("Marina gate 3"))
                .andExpect(jsonPath("$.meetingPointAddress").value("Sekala, Hurghada"))
                .andExpect(jsonPath("$.highlights[0].ENGLISH").value("Sunset views"))
                .andExpect(jsonPath("$.itinerary[0].title.ENGLISH").value("Board"));
    }

    @Test
    void titleEditWithoutReslugKeepsTheSlug() throws Exception {
        UUID id = seed("Sunset Felucca Cruise", "sunset-felucca-cruise");

        mockMvc.perform(asAdmin(patch("/api/admin/excursions/" + id + "/content/title"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":{\"value\":{\"ENGLISH\":\"Renamed Cruise\"}},\"updateSlug\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("sunset-felucca-cruise"));

        em.flush();
        mockMvc.perform(get("/api/admin/excursions/" + id).header("Authorization", adminAuth()))
                .andExpect(jsonPath("$.title.ENGLISH").value("Renamed Cruise"))
                .andExpect(jsonPath("$.slug").value("sunset-felucca-cruise"));
    }

    @Test
    void titleEditWithReslugChangesTheSlug() throws Exception {
        UUID id = seed("Sunset Felucca Cruise", "sunset-felucca-cruise");

        mockMvc.perform(asAdmin(patch("/api/admin/excursions/" + id + "/content/title"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":{\"value\":{\"ENGLISH\":\"Fresh Adventure\"}},\"updateSlug\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("fresh-adventure"));

        em.flush();
        mockMvc.perform(get("/api/admin/excursions/fresh-adventure").header("Authorization", adminAuth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title.ENGLISH").value("Fresh Adventure"));
    }

    @Test
    void reslugOntoAnExistingSlugIsConflict() throws Exception {
        UUID id = seed("Sunset Felucca Cruise", "sunset-felucca-cruise");
        seed("Taken Name", "taken-name");

        mockMvc.perform(asAdmin(patch("/api/admin/excursions/" + id + "/content/title"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":{\"value\":{\"ENGLISH\":\"Taken Name\"}},\"updateSlug\":true}"))
                .andExpect(status().isConflict());
    }

    @Test
    void unknownIdIs404() throws Exception {
        mockMvc.perform(asAdmin(patch("/api/admin/excursions/" + UUID.randomUUID() + "/content/short-description"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\":{\"ENGLISH\":\"x\"}}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void blankEnglishTitleIsRejected() throws Exception {
        UUID id = seed("Sunset Felucca Cruise", "sunset-felucca-cruise");
        mockMvc.perform(asAdmin(patch("/api/admin/excursions/" + id + "/content/title"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":{\"value\":{\"ENGLISH\":\"  \"}},\"updateSlug\":false}"))
                .andExpect(status().isBadRequest());
    }

    private void asPatch(UUID id, String field, String body) throws Exception {
        mockMvc.perform(asAdmin(patch("/api/admin/excursions/" + id + "/content/" + field))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNoContent());
    }

    // ── SEO batch 3: locale approvals ────────────────────────────────────────────────────────────────

    @Test
    void localeApprovalsAcceptCompleteTranslationsAndRefuseIncompleteOnes() throws Exception {
        UUID id = seed("Desert Stars Dinner", "desert-stars-dinner");
        // make the content structurally complete in EN + DE through the real edit endpoints
        String enDe = "{\"ENGLISH\":\"x\",\"GERMAN\":\"x\"}";
        asPatch(id, "short-description", "{\"value\":" + enDe + "}");
        asPatch(id, "long-description", "{\"value\":" + enDe + "}");
        asPatch(id, "highlights", "{\"value\":[" + enDe + "]}");
        asPatch(id, "itinerary", "{\"value\":[{\"title\":" + enDe + ",\"description\":" + enDe + "}]}");
        // the title so far is English-only — add German so DE is complete
        asPatchTitle(id, "{\"title\":{\"value\":{\"ENGLISH\":\"Desert Stars Dinner\",\"GERMAN\":\"Wüstensterne\"}},"
                + "\"updateSlug\":false}");

        // approving the complete German succeeds (implied English tolerated and dropped)
        mockMvc.perform(asAdmin(put("/api/admin/excursions/" + id + "/content/locale-approvals"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"locales\":[\"ENGLISH\",\"GERMAN\"]}"))
                .andExpect(status().isNoContent());

        // approving untranslated French fails the whole replace with 422
        mockMvc.perform(asAdmin(put("/api/admin/excursions/" + id + "/content/locale-approvals"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"locales\":[\"GERMAN\",\"FRENCH\"]}"))
                .andExpect(status().isUnprocessableEntity());
    }

    private void asPatchTitle(UUID id, String body) throws Exception {
        mockMvc.perform(asAdmin(patch("/api/admin/excursions/" + id + "/content/title"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }
}
