package com.example.demo.language;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@code GET /api/frontend/languages} is restricted to the frontend: without the shared key it is 401; with the
 * {@code X-Frontend-Key} header it returns a JSON array (empty in a fresh DB — the point is reachability + shape).
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.frontend.revalidate-secret=test-frontend-key")
class LanguageFrontendControllerTest {

    private static final String FRONTEND_KEY = "test-frontend-key";

    @Autowired
    MockMvc mockMvc;

    @Test
    void withoutTheFrontendKeyItIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/frontend/languages")).andExpect(status().isUnauthorized());
    }

    @Test
    void withTheFrontendKeyItReturnsAJsonArray() throws Exception {
        mockMvc.perform(get("/api/frontend/languages").header("X-Frontend-Key", FRONTEND_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }
}
