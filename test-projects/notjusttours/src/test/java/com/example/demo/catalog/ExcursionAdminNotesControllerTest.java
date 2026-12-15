package com.example.demo.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.util.Map;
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
 * The admin-only notes thread over {@code /api/admin/excursions/{id}/notes}: roundtrip, any-admin delete,
 * validation, the excursion-match guard, and — the whole point — that nothing below ROLE_ADMIN gets in.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExcursionAdminNotesControllerTest {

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
                UUID.randomUUID(), new Email(role.name().toLowerCase() + "@example.com"), "Notes Admin", role,
                null, false));
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B asAdmin(B b) {
        return b.header("Authorization", "Bearer " + tokenFor(Role.ADMIN))
                .cookie(new Cookie("XSRF-TOKEN", "test-csrf"))
                .header("X-XSRF-TOKEN", "test-csrf");
    }

    private UUID seed(String title, String slug) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, title)),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug(slug).orElseThrow().id();
    }

    @Test
    void aCustomerIsForbiddenAndAnAnonymousCallerIsRejected() throws Exception {
        UUID id = seed("Notes Isolation Cruise", "notes-isolation-cruise");
        mockMvc.perform(get("/api/admin/excursions/" + id + "/notes")
                        .header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/excursions/" + id + "/notes"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void addListAndDeleteRoundtripWithAnyAdminDeleting() throws Exception {
        UUID id = seed("Notes Thread Cruise", "notes-thread-cruise");

        mockMvc.perform(asAdmin(post("/api/admin/excursions/" + id + "/notes"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Supplier wants net rates revisited in May\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].body").value("Supplier wants net rates revisited in May"))
                .andExpect(jsonPath("$[0].authorName").value("Notes Admin"));

        String listed = mockMvc.perform(asAdmin(get("/api/admin/excursions/" + id + "/notes")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        String noteId = JsonPath.read(listed, "$[0].id");

        // a DIFFERENT admin (fresh token/id per call) deletes — allowed by design
        mockMvc.perform(asAdmin(delete("/api/admin/excursions/" + id + "/notes/" + noteId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void validationAndGuards() throws Exception {
        UUID id = seed("Notes Guard Cruise", "notes-guard-cruise");
        UUID other = seed("Notes Other Cruise", "notes-other-cruise");

        // blank body
        mockMvc.perform(asAdmin(post("/api/admin/excursions/" + id + "/notes"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"   \"}"))
                .andExpect(status().isBadRequest());
        // over the 10k code-point cap
        mockMvc.perform(asAdmin(post("/api/admin/excursions/" + id + "/notes"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"" + "x".repeat(10_001) + "\"}"))
                .andExpect(status().isBadRequest());
        // unknown excursion
        mockMvc.perform(asAdmin(get("/api/admin/excursions/" + UUID.randomUUID() + "/notes")))
                .andExpect(status().isNotFound());

        // a note cannot be deleted through a different excursion's URL
        String listed = mockMvc.perform(asAdmin(post("/api/admin/excursions/" + id + "/notes"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"keep\"}"))
                .andReturn().getResponse().getContentAsString();
        String noteId = JsonPath.read(listed, "$[0].id");
        mockMvc.perform(asAdmin(delete("/api/admin/excursions/" + other + "/notes/" + noteId)))
                .andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(get("/api/admin/excursions/" + id + "/notes")))
                .andExpect(jsonPath("$.length()").value(1));
    }
}
