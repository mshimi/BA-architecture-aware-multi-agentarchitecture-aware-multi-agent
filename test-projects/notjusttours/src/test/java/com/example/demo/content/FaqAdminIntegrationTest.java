package com.example.demo.content;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import com.jayway.jsonpath.JsonPath;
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
 * FAQs end to end: the frontend read is keyed and serves only active FAQs; the admin can add, deactivate (which hides
 * it from the storefront) and remove FAQs; and writes are admin-only.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.frontend.revalidate-secret=test-frontend-key")
class FaqAdminIntegrationTest {

    private static final String NEW_FAQ = """
            {"category":"GENERAL","question":{"ENGLISH":"Test question?"},"answer":{"ENGLISH":"Test answer."}}""";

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
    void frontendServesActiveFaqsAndNeedsTheKey() throws Exception {
        mockMvc.perform(get("/api/frontend/faqs")).andExpect(status().isUnauthorized());

        mockMvc.perform(frontend(get("/api/frontend/faqs")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[0].question.ENGLISH").exists())
                .andExpect(jsonPath("$[0].active").value(true));
    }

    @Test
    void adminAddsDeactivatesAndRemovesAFaq() throws Exception {
        String body = mockMvc.perform(admin(post("/api/admin/faqs"))
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_FAQ))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");

        // The new FAQ shows up for the admin (7) and the storefront (7 active).
        mockMvc.perform(admin(get("/api/admin/faqs"))).andExpect(jsonPath("$.length()").value(7));
        mockMvc.perform(frontend(get("/api/frontend/faqs"))).andExpect(jsonPath("$.length()").value(7));

        // Deactivate: gone from the storefront, still listed for the admin.
        mockMvc.perform(admin(post("/api/admin/faqs/" + id + "/deactivate"))).andExpect(status().isNoContent());
        mockMvc.perform(frontend(get("/api/frontend/faqs"))).andExpect(jsonPath("$.length()").value(6));
        mockMvc.perform(admin(get("/api/admin/faqs"))).andExpect(jsonPath("$.length()").value(7));

        // Remove: gone everywhere.
        mockMvc.perform(admin(delete("/api/admin/faqs/" + id))).andExpect(status().isNoContent());
        mockMvc.perform(admin(get("/api/admin/faqs"))).andExpect(jsonPath("$.length()").value(6));
    }

    @Test
    void deactivatingAnUnknownFaqIsNotFound() throws Exception {
        mockMvc.perform(admin(post("/api/admin/faqs/" + UUID.randomUUID() + "/deactivate")))
                .andExpect(status().isNotFound());
    }

    @Test
    void writingIsAdminOnly() throws Exception {
        mockMvc.perform(post("/api/admin/faqs")
                        .header("Authorization", tokenFor(Role.CUSTOMER))
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t")
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_FAQ))
                .andExpect(status().isForbidden());
    }
}
