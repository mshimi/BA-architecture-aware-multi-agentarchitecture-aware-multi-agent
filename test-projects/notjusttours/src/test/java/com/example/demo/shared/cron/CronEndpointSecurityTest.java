package com.example.demo.shared.cron;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The cron-trigger surface end to end: only the shared {@code X-Cron-Key} opens it (constant-time compare,
 * ROLE_CRON), an unknown job name 404s, a real job runs synchronously and reports its duration, and a job
 * that throws surfaces as the explicit 500 Cloud Scheduler needs to record a failed run. The companion
 * {@link CronEndpointFailClosedTest} pins the other half of the contract: no configured secret, no access —
 * even for a caller who guesses the header.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.cron.secret=test-cron-key")
class CronEndpointSecurityTest {

    private static final String KEY_HEADER = "X-Cron-Key";

    @Autowired
    MockMvc mockMvc;

    @TestConfiguration
    static class ThrowingJobConfig {
        @Bean
        CronJob alwaysFailingCronJob() {
            return new CronJob() {
                @Override
                public String name() {
                    return "test-always-fails";
                }

                @Override
                public void run() {
                    throw new IllegalStateException("deliberate test failure");
                }
            };
        }
    }

    @Test
    void withoutTheHeaderTheTriggerIsUnauthorized() throws Exception {
        mockMvc.perform(post("/internal/cron/token-purge"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aWrongKeyIsUnauthorized() throws Exception {
        mockMvc.perform(post("/internal/cron/token-purge").header(KEY_HEADER, "not-the-key"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anUnknownJobNameIs404() throws Exception {
        mockMvc.perform(post("/internal/cron/no-such-job").header(KEY_HEADER, "test-cron-key"))
                .andExpect(status().isNotFound());
    }

    @Test
    void theRightKeyRunsTheJobAndReportsItsDuration() throws Exception {
        mockMvc.perform(post("/internal/cron/token-purge").header(KEY_HEADER, "test-cron-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.job").value("token-purge"))
                .andExpect(jsonPath("$.durationMs").isNumber());
    }

    @Test
    void aThrowingJobAnswers500SoTheSchedulerRecordsAFailedRun() throws Exception {
        mockMvc.perform(post("/internal/cron/test-always-fails").header(KEY_HEADER, "test-cron-key"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.job").value("test-always-fails"))
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void onlyPostIsMapped() throws Exception {
        mockMvc.perform(get("/internal/cron/token-purge").header(KEY_HEADER, "test-cron-key"))
                .andExpect(status().isMethodNotAllowed());
    }
}
