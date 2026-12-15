package com.example.demo.security.internal.web;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The per-address mail throttle is wired into both mail-sending endpoints, and its refusals are invisible:
 * over the cap the answer stays 204 — the anti-enumeration blindness must not crack under throttling. (The
 * cap arithmetic itself is the unit test's job; deeper down, iam's token cool-down independently dampens
 * re-issues, which is exactly why this web-layer guard is observed by wiring, not by counting mails.) A
 * distinct X-Forwarded-For per request keeps the IP-keyed filter out of the picture — this is the ADDRESS
 * axis, the one that filter cannot see.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EmailThrottleEndpointTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoSpyBean
    EmailSendRateLimit limit;

    @Test
    void everyMailSendConsultsTheAddressThrottleAndRefusalsStay204() throws Exception {
        String email = "throttled-" + UUID.randomUUID() + "@example.com";

        // Six resend attempts: five inside the cap, one over it — every response identical.
        for (int attempt = 1; attempt <= 6; attempt++) {
            mockMvc.perform(post("/api/auth/resend-verification")
                            .header("X-Forwarded-For", "10.9.1." + attempt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\"}"))
                    .andExpect(status().isNoContent());
        }
        verify(limit, times(6)).tryAcquire(eq(email));

        // Forgot-password consults the same per-address budget — the two endpoints share one cap.
        mockMvc.perform(post("/api/auth/forgot-password")
                        .header("X-Forwarded-For", "10.9.2.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isNoContent());
        verify(limit, times(7)).tryAcquire(eq(email));
    }
}
