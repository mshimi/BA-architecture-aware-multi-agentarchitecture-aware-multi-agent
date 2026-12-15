package com.example.demo.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * T03, closed: {@code POST /api/auth/guest} is CSRF-protected against browsers. Three doors, tested as
 * three truths — the frontend key opens it (the proxy's server-side first-visit mint), the ordinary
 * double-submit pair opens it (every browser re-mint), and a bare cross-site-shaped POST (no key, no
 * pair — exactly what a hostile form can produce) hits the wall that used to be an exemption.
 */
@SpringBootTest(properties = "app.frontend.revalidate-secret=test-frontend-key")
@AutoConfigureMockMvc
class GuestBootstrapCsrfTest {

    private static final String GUEST = "/api/auth/guest";

    @Autowired
    MockMvc mockMvc;

    @Test
    void aBareCrossSiteShapedPostIsRefused() throws Exception {
        mockMvc.perform(post(GUEST)).andExpect(status().isForbidden());
    }

    @Test
    void aWrongFrontendKeyOpensNothing() throws Exception {
        mockMvc.perform(post(GUEST).header("X-Frontend-Key", "not-the-key"))
                .andExpect(status().isForbidden());
    }

    @Test
    void theProxysFrontendKeyMintsWithoutAnyCookie() throws Exception {
        mockMvc.perform(post(GUEST).header("X-Frontend-Key", "test-frontend-key"))
                .andExpect(status().isCreated());
    }

    @Test
    void aBrowsersDoubleSubmitPairMintsAsEver() throws Exception {
        mockMvc.perform(post(GUEST)
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isCreated());
    }
}
