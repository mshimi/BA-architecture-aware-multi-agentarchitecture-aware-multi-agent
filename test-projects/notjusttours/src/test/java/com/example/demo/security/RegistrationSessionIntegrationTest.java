package com.example.demo.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Registering with an email address must create the account but <em>not</em> sign the caller in: the address
 * has not been proved yet. Before this was enforced, {@code POST /api/auth/register} handed back a 1h session
 * cookie, so the verification step only gated <em>later</em> logins — you could register with an address you
 * do not own and act as that identity straight away, while a login a second later was refused as inactive.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RegistrationSessionIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void registeringWithEmailCreatesTheAccountWithoutIssuingASession() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Ada","lastName":"Lovelace",
                                 "email":"pending-session@example.com","password":"Password1"}"""))
                .andExpect(status().isCreated())
                // No session cookie. (A CSRF cookie may legitimately be set on the same response, so assert on
                // the token cookie specifically rather than on Set-Cookie as a whole.)
                .andExpect(cookie().doesNotExist("access_token"))
                .andExpect(result -> {
                    List<String> setCookies = result.getResponse().getHeaders("Set-Cookie");
                    assertThat(setCookies).noneMatch(value -> value.contains("access_token="));
                })
                .andExpect(jsonPath("$.verificationRequired").value(true))
                .andExpect(jsonPath("$.newlyRegistered").value(true))
                .andExpect(jsonPath("$.user.email").value("pending-session@example.com"));
    }
}
