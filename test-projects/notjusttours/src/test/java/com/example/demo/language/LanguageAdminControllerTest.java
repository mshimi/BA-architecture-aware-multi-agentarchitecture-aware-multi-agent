package com.example.demo.language;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifies {@code /api/admin/languages} is gated to admins: an admin token reaches the read endpoint
 * (200), a customer token is rejected by the {@code /api/admin/**} rule (403) — and that an aggregate
 * rule violation surfaces as the documented 409, not a 500 (F2).
 */
@SpringBootTest
@AutoConfigureMockMvc
class LanguageAdminControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        // The 409 test commits a language for real; leaving rows behind changes the live required-language
        // set every later test class validates translated payloads against.
        jdbc.update("delete from languages");
    }

    private String tokenFor(Role role) {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("user@example.com"), "User", role, null, false));
    }

    @Test
    void adminCanListRegisteredLanguages() throws Exception {
        mockMvc.perform(get("/api/admin/languages").header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(status().isOk());
    }

    @Test
    void theListShipsTheEnumNameTheTranslatedKeysAreWrittenUnder() throws Exception {
        // The frontend derives Translated-map keys ("GERMAN") from this field; a missing or wrong
        // enumName would silently corrupt every translated save for that language.
        mockMvc.perform(asAdmin(post("/api/admin/languages"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"de\",\"sortOrder\":1}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/admin/languages").header("Authorization", "Bearer " + tokenFor(Role.ADMIN)))
                .andExpect(jsonPath("$[0].code").value("de"))
                .andExpect(jsonPath("$[0].enumName").value("GERMAN"));
    }

    @Test
    void aCustomerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/languages").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    /** The double-submit pair the CSRF filter expects on mutations, plus the admin bearer. */
    private <B extends org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<B>> B asAdmin(B builder) {
        return builder.header("Authorization", "Bearer " + tokenFor(Role.ADMIN))
                .cookie(new jakarta.servlet.http.Cookie("XSRF-TOKEN", "test-csrf"))
                .header("X-XSRF-TOKEN", "test-csrf");
    }

    @Test
    void anInvariantViolationMapsTo409NotA500() throws Exception {
        // Registration seeds the language inactive, so activating web right away violates the
        // "web requires service" invariant — the documented 409, not an unmapped 500.
        mockMvc.perform(asAdmin(post("/api/admin/languages"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"hu\",\"sortOrder\":50}"))
                .andExpect(status().isCreated());

        mockMvc.perform(asAdmin(put("/api/admin/languages/hu/web"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LANGUAGE_RULE_VIOLATION"));
    }
}
