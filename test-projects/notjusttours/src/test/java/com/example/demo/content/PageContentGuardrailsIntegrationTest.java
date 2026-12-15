package com.example.demo.content;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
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
 * The guardrails around an admin content edit: a page can be reset back to the copy the application ships with, and a
 * section list that would corrupt the page's JSON document is refused with a message the admin can act on rather than
 * a bodiless 500. A page is one schemaless document replaced wholesale, so these are the only checks standing between
 * the editor and a page nothing can render.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.frontend.revalidate-secret=test-frontend-key")
class PageContentGuardrailsIntegrationTest {

    private static final String ONE_HERO = """
            [{"type":"hero","key":"hero","visible":true,"headline":{"ENGLISH":"Edited"}}]""";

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

    private void saveHome(String sections) throws Exception {
        mockMvc.perform(admin(put("/api/admin/pages/home"))
                        .contentType(MediaType.APPLICATION_JSON).content(sections))
                .andExpect(status().isNoContent());
    }

    private void expectRejected(String sections, String reason) throws Exception {
        mockMvc.perform(admin(put("/api/admin/pages/home"))
                        .contentType(MediaType.APPLICATION_JSON).content(sections))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SECTIONS"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString(reason)));
    }

    @Test
    void resettingAPageBringsBackTheShippedDefaults() throws Exception {
        // The count is the same before and after the reset — a partial save is completed with the missing default
        // sections at read time — so the HEADLINE is what tells the saved page from the shipped one.
        saveHome(ONE_HERO);
        mockMvc.perform(frontend(get("/api/frontend/pages/home")))
                .andExpect(jsonPath("$.length()").value(10))
                .andExpect(jsonPath("$[0].headline.ENGLISH").value("Edited"));

        mockMvc.perform(admin(delete("/api/admin/pages/home")))
                .andExpect(status().isNoContent());

        mockMvc.perform(frontend(get("/api/frontend/pages/home")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10))
                .andExpect(jsonPath("$[0].headline.ENGLISH").value("Not just tours. Unforgettable experiences."));
    }

    @Test
    void resettingAPageThatWasNeverSavedIsANoOp() throws Exception {
        mockMvc.perform(admin(delete("/api/admin/pages/home")))
                .andExpect(status().isNoContent());
    }

    @Test
    void resettingAnUnregisteredPageIsNotFound() throws Exception {
        mockMvc.perform(admin(delete("/api/admin/pages/about-us")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAGE_NOT_FOUND"));
    }

    @Test
    void resettingIsAdminOnly() throws Exception {
        mockMvc.perform(delete("/api/admin/pages/home")
                        .header("Authorization", tokenFor(Role.CUSTOMER))
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isForbidden());
    }

    @Test
    void twoSectionsMayNotShareAKey() throws Exception {
        expectRejected("""
                [{"type":"hero","key":"hero","visible":true},
                 {"type":"services","key":"hero","visible":true}]""", "share the key 'hero'");
    }

    @Test
    void aSectionNeedsAKey() throws Exception {
        expectRejected("""
                [{"type":"hero","key":"  ","visible":true}]""", "needs a key");
    }

    @Test
    void aSectionTypeForeignToThePageIsRefused() throws Exception {
        // authAside belongs to the auth pages; the global @JsonSubTypes registry would otherwise let it land on home.
        expectRejected("""
                [{"type":"authAside","key":"aside","visible":true}]""", "does not belong on page 'home'");
    }

    @Test
    void aSectionTypeThePageOwnsIsAccepted() throws Exception {
        // Same type twice under distinct keys is legitimate — the allowlist is over types, not instances.
        saveHome("""
                [{"type":"hero","key":"hero","visible":true},
                 {"type":"hero","key":"hero-secondary","visible":false}]""");
    }

    @Test
    void creatingAFaqWithoutAQuestionIsRejectedNotSwallowed() throws Exception {
        mockMvc.perform(admin(post("/api/admin/faqs"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"BOOKING","answer":{"ENGLISH":"Yes."}}"""))
                .andExpect(status().isBadRequest());
    }
}
