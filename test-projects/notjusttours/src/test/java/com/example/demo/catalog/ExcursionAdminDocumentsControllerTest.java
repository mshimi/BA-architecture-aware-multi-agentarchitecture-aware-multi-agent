package com.example.demo.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import com.example.demo.media.MediaEvent;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin-only document library over {@code /api/admin/excursions/{id}/documents}: upload/list/delete
 * roundtrip, type refusal, PRIVATE media (readable as admin, denied to a customer), and the delete
 * handing the bytes back to the media module.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class ExcursionAdminDocumentsControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    ApplicationEvents events;

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email(role.name().toLowerCase() + "@example.com"), "Docs Admin", role,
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
    void uploadListDownloadAndDeleteRoundtrip() throws Exception {
        UUID id = seed("Docs Library Cruise", "docs-library-cruise");

        String uploaded = mockMvc.perform(asAdmin(multipart("/api/admin/excursions/" + id + "/documents")
                        .file(new MockMultipartFile("file", "official prices.pdf", "application/pdf",
                                "%PDF-1.4 test".getBytes()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].filename").value("official prices.pdf"))
                .andExpect(jsonPath("$[0].mimeType").value("application/pdf"))
                .andExpect(jsonPath("$[0].uploaderName").value("Docs Admin"))
                .andExpect(jsonPath("$[0].isImage").value(false))
                .andReturn().getResponse().getContentAsString();
        String mediaId = JsonPath.read(uploaded, "$[0].mediaId");
        String documentId = JsonPath.read(uploaded, "$[0].id");

        // the bytes are PRIVATE: an admin reads them, a customer is refused, anonymous is refused
        mockMvc.perform(asAdmin(get("/api/media/" + mediaId)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/media/" + mediaId)
                        .header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(get("/api/media/" + mediaId))
                .andExpect(status().is4xxClientError());

        // xlsx is accepted alongside
        mockMvc.perform(asAdmin(multipart("/api/admin/excursions/" + id + "/documents")
                        .file(new MockMultipartFile("file", "rates.xlsx",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                new byte[]{0x50, 0x4B, 0x03, 0x04}))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                // newest first — the library leads with the latest upload
                .andExpect(jsonPath("$[0].filename").value("rates.xlsx"));

        // delete hands the media back for after-commit removal
        mockMvc.perform(asAdmin(delete("/api/admin/excursions/" + id + "/documents/" + documentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        assertThat(events.stream(MediaEvent.DeleteRequested.ById.class))
                .anyMatch(event -> event.mediaId().equals(mediaId));
    }

    @Test
    void refusalsAndGuards() throws Exception {
        UUID id = seed("Docs Guard Cruise", "docs-guard-cruise");

        // a type outside the allowlist is a clean 400
        mockMvc.perform(asAdmin(multipart("/api/admin/excursions/" + id + "/documents")
                        .file(new MockMultipartFile("file", "notes.txt", "text/plain", "hi".getBytes()))))
                .andExpect(status().isBadRequest());
        // unknown excursion → 404 before any bytes move
        mockMvc.perform(asAdmin(multipart("/api/admin/excursions/" + UUID.randomUUID() + "/documents")
                        .file(new MockMultipartFile("file", "x.pdf", "application/pdf", "%PDF-".getBytes()))))
                .andExpect(status().isNotFound());
        // customers never reach the library
        mockMvc.perform(get("/api/admin/excursions/" + id + "/documents")
                        .header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }
}
