package com.example.demo.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticateUserUseCase;
import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.IamException;
import com.example.demo.iam.Role;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code /api/account/credentials} — the wiring the use-case tests cannot see: the account comes from the
 * token, the endpoints require authentication, the provider segment refuses EMAIL and unknown names with
 * 400, and the list answers the account's own methods. The linking behaviour itself is proven in
 * {@code AccountLinkingIntegrationTest} — no provider round-trip is faked here.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountCredentialsEndpointTest {

    private static final String BASE = "/api/account/credentials";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    AuthenticateUserUseCase authenticate;

    private UUID registerEmailUser(String email) {
        Result<AuthenticatedUser, IamException> result = authenticate.execute(new RegisterWithEmail(
                UserName.of("Ada", "Lovelace"), new Email(email), new UserPassword("Password1")));
        return result.getSuccess().orElseThrow().userId();
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B asUser(B builder, UUID id, String email) {
        return builder.header("Authorization", "Bearer " + tokenService.issue(new AuthenticatedUser(
                        id, new Email(email), "Ada", Role.CUSTOMER, null, false)))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    @Test
    void theListNamesTheAccountsOwnMethods() throws Exception {
        UUID id = registerEmailUser("methods@example.com");

        mockMvc.perform(asUser(get(BASE), id, "methods@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].source").value("EMAIL"));
    }

    @Test
    void emailAndUnknownProvidersAreNotLinkable() throws Exception {
        UUID id = registerEmailUser("picky@example.com");

        mockMvc.perform(asUser(post(BASE + "/email"), id, "picky@example.com")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"authorizationCode\":\"x\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(asUser(delete(BASE + "/myspace"), id, "picky@example.com"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anAnonymousCallerIsRefused() throws Exception {
        mockMvc.perform(get(BASE)).andExpect(status().is4xxClientError());
    }
}
