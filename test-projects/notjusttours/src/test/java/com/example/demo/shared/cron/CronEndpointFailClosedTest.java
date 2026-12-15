package com.example.demo.shared.cron;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The fail-closed half of the cron-trigger contract: with no {@code app.cron.secret} configured — the test
 * properties leave it deliberately blank — <strong>nothing</strong> authenticates, even a caller who guesses
 * the header mechanics. A misconfigured deploy therefore locks the surface rather than opening it, the same
 * stance as the GYG chain and the frontend key.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CronEndpointFailClosedTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void withNoConfiguredSecretEveryGuessIsUnauthorized() throws Exception {
        mockMvc.perform(post("/internal/cron/token-purge").header("X-Cron-Key", ""))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/internal/cron/token-purge").header("X-Cron-Key", "any-guess"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/internal/cron/token-purge"))
                .andExpect(status().isUnauthorized());
    }
}
