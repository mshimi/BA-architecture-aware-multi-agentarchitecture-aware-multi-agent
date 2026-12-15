package com.example.demo.content;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Page content end to end: an admin replaces the home page's typed sections (validating the polymorphic JSON
 * round-trip), the frontend (via the shared key) reads back only the <strong>visible</strong> ones in order while the
 * admin view keeps the hidden ones, an unsaved page falls back to its built-in defaults (or 204 when it has none),
 * saving an unregistered page is rejected, the frontend read needs the key, and only admins can write.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.frontend.revalidate-secret=test-frontend-key")
class PageContentIntegrationTest {

    // A wholesale replace: a visible hero (with a background image) + a hidden services block.
    private static final String HOME_SECTIONS = """
            [
              {"type":"hero","key":"hero","visible":true,
                 "headline":{"ENGLISH":"Discover Egypt"},
                 "background":{"id":null,"alt":{"ENGLISH":"A Red Sea beach"}}},
              {"type":"services","key":"services","visible":false,
                 "heading":{"ENGLISH":"What we offer"}}
            ]""";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String tokenFor(Role role) {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("u@example.com"), "U", role, null, false));
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B admin(B builder) {
        return builder.header("Authorization", tokenFor(Role.ADMIN))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B frontend(B builder) {
        return builder.header("X-Frontend-Key", "test-frontend-key");
    }

    @Test
    void storefrontSeesOnlyVisibleSectionsWhileAdminSeesAll() throws Exception {
        mockMvc.perform(admin(put("/api/admin/pages/home"))
                        .contentType(MediaType.APPLICATION_JSON).content(HOME_SECTIONS))
                .andExpect(status().isNoContent());

        // Frontend read: the saved hero leads, the hidden services section is filtered out, and the eight default
        // sections the save doesn't know are appended (all shipped visible) — a partial save never blanks the page.
        mockMvc.perform(frontend(get("/api/frontend/pages/home")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(9))
                .andExpect(jsonPath("$[0].type").value("hero"))
                .andExpect(jsonPath("$[0].key").value("hero"))
                .andExpect(jsonPath("$[0].headline.ENGLISH").value("Discover Egypt"))
                .andExpect(jsonPath("$[0].background.alt.ENGLISH").value("A Red Sea beach"))
                .andExpect(jsonPath("$[?(@.type == 'services')]").isEmpty());

        // Admin: both saved sections, hidden included, the missing defaults after them, plus the audit stamp.
        mockMvc.perform(get("/api/admin/pages/home").header("Authorization", tokenFor(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pageKey").value("home"))
                .andExpect(jsonPath("$.sections.length()").value(10))
                .andExpect(jsonPath("$.sections[1].key").value("services"))
                .andExpect(jsonPath("$.sections[1].visible").value(false))
                .andExpect(jsonPath("$.updatedAt").exists());
    }

    @Test
    void aSavedPageGainsSectionsAddedToTheDefaultsAfterItsSave() throws Exception {
        // The save above predates no section — so fake one that does: a full save minus seoText is what every page
        // saved before the seoText band existed looks like. The band must still reach the storefront, defaults intact.
        mockMvc.perform(admin(put("/api/admin/pages/home"))
                        .contentType(MediaType.APPLICATION_JSON).content(HOME_SECTIONS))
                .andExpect(status().isNoContent());

        mockMvc.perform(frontend(get("/api/frontend/pages/home")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.type == 'seoText')].heading.ENGLISH")
                        .value("Hurghada excursions & Egypt day trips"))
                .andExpect(jsonPath("$[?(@.type == 'seo')].title.GERMAN")
                        .value("Ausflüge Hurghada, Tagestouren Ägypten & Transfers | not just tours"));
    }

    @Test
    void anUnsavedPageFallsBackToItsBuiltInDefaults() throws Exception {
        mockMvc.perform(frontend(get("/api/frontend/pages/home")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10))
                .andExpect(jsonPath("$[0].type").value("hero"))
                .andExpect(jsonPath("$[0].headline.ENGLISH").value("Not just tours. Unforgettable experiences."))
                .andExpect(jsonPath("$[1].type").value("services"))
                .andExpect(jsonPath("$[2].type").value("howItWorks"))
                .andExpect(jsonPath("$[3].type").value("destinations"))
                .andExpect(jsonPath("$[4].type").value("topSellers"))
                .andExpect(jsonPath("$[5].type").value("whyChooseUs"))
                .andExpect(jsonPath("$[6].type").value("testimonials"))
                .andExpect(jsonPath("$[7].type").value("faq"))
                // The crawlable keyword band that closes the page.
                .andExpect(jsonPath("$[8].type").value("seoText"))
                // Not rendered on the page — it is what the route publishes as its <title> and description.
                .andExpect(jsonPath("$[9].type").value("seo"));
    }

    @Test
    void aPageWithNoContentAndNoDefaultReturns204() throws Exception {
        mockMvc.perform(frontend(get("/api/frontend/pages/about-us")))
                .andExpect(status().isNoContent());
    }

    @Test
    void theFrontendReadIsNotPublic() throws Exception {
        mockMvc.perform(get("/api/frontend/pages/home"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void allPagesIsKeyedByPageAndVisibleOnly() throws Exception {
        // Unsaved: the home page's built-in defaults — every visible section, keyed by "home".
        mockMvc.perform(frontend(get("/api/frontend/pages")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.home").isArray())
                .andExpect(jsonPath("$.home.length()").value(10))
                .andExpect(jsonPath("$.home[0].type").value("hero"));

        // Saved with a hidden services section: all-pages filters it out too, like the single-page read — the
        // saved hero plus the eight appended defaults, never the hidden services.
        mockMvc.perform(admin(put("/api/admin/pages/home"))
                        .contentType(MediaType.APPLICATION_JSON).content(HOME_SECTIONS))
                .andExpect(status().isNoContent());
        mockMvc.perform(frontend(get("/api/frontend/pages")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.home.length()").value(9))
                .andExpect(jsonPath("$.home[0].key").value("hero"))
                .andExpect(jsonPath("$.home[?(@.type == 'services')]").isEmpty());
    }

    @Test
    void savingAnUnregisteredPageIsNotFound() throws Exception {
        mockMvc.perform(admin(put("/api/admin/pages/about-us"))
                        .contentType(MediaType.APPLICATION_JSON).content(HOME_SECTIONS))
                .andExpect(status().isNotFound());
    }

    @Test
    void writingIsAdminOnly() throws Exception {
        mockMvc.perform(put("/api/admin/pages/home")
                        .header("Authorization", tokenFor(Role.CUSTOMER))
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t")
                        .contentType(MediaType.APPLICATION_JSON).content(HOME_SECTIONS))
                .andExpect(status().isForbidden());
    }
}
