package com.example.demo.content;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The FAQ page body endpoint end to end: it is behind the frontend key like the plain list, binds repeated category
 * params and the free-text / language filters, returns the category facet, and answers 400 — not 500 — for a filter
 * value the storefront doesn't ship. Runs against the seeded FAQs (6 active: 2 PAYMENT, and one each of
 * CANCELLATION, EXCURSIONS, SUPPORT, TRANSFERS).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.frontend.revalidate-secret=test-frontend-key")
class FaqSearchIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B frontend(B builder) {
        return builder.header("X-Frontend-Key", "test-frontend-key");
    }

    @Test
    void theSearchIsKeyedLikeTheRestOfTheFrontendZone() throws Exception {
        mockMvc.perform(get("/api/frontend/faqs/search")).andExpect(status().isUnauthorized());
    }

    @Test
    void noFiltersReturnsEveryActiveFaqAndItsFacet() throws Exception {
        mockMvc.perform(frontend(get("/api/frontend/faqs/search")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(6))
                .andExpect(jsonPath("$.items.length()").value(6))
                // Only the categories that actually hold a seeded FAQ appear.
                .andExpect(jsonPath("$.categories.length()").value(5))
                .andExpect(jsonPath("$.categories[?(@.category == 'PAYMENT')].count").value(2));
    }

    @Test
    void repeatedCategoryParamsFilterAnyOf() throws Exception {
        mockMvc.perform(frontend(get("/api/frontend/faqs/search"))
                        .param("category", "PAYMENT").param("category", "TRANSFERS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                // The facet still lists every category, so the other chips keep their counts.
                .andExpect(jsonPath("$.categories.length()").value(5));
    }

    @Test
    void freeTextNarrowsTheItemsAndTheFacet() throws Exception {
        mockMvc.perform(frontend(get("/api/frontend/faqs/search")).param("q", "transfer"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThan(0)));

        mockMvc.perform(frontend(get("/api/frontend/faqs/search")).param("q", "zzzznotafaq"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.categories").isEmpty());
    }

    @Test
    void aLanguageCodeScopesTheTextMatch() throws Exception {
        // The seed ships German translations, so a German term is found when searching as German.
        mockMvc.perform(frontend(get("/api/frontend/faqs/search")).param("q", "Betrag").param("lang", "de"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    @Test
    void badFilterValuesAreBadRequestsNotServerErrors() throws Exception {
        mockMvc.perform(frontend(get("/api/frontend/faqs/search")).param("lang", "klingon"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(frontend(get("/api/frontend/faqs/search")).param("category", "NOT_A_CATEGORY"))
                .andExpect(status().isBadRequest());
    }
}
