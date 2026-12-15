package com.example.demo.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import java.util.Set;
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
 * {@code POST /api/account/change-password} — the signed-in password change.
 *
 * <p>What is pinned here is the wiring the use-case tests cannot see: the account comes from the token (not the
 * body), the endpoint requires authentication, a wrong current password is a 401, and a new password that
 * breaks the {@link UserPassword} policy is a 400. The "only an email account has a password to change" rule
 * is proven at the handler level ({@code PasswordManagerHandlerTest}); seeding a real OAuth account through
 * the web is not worth the round trip.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChangePasswordEndpointTest {

    private static final String PATH = "/api/account/change-password";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    AuthenticateUserUseCase authenticate;

    /** Register a real email + password account and return its id (its password is {@code password}). */
    private UUID registerEmailUser(String email, String password) {
        Result<AuthenticatedUser, IamException> result = authenticate.execute(new RegisterWithEmail(
                UserName.of("Ada", "Lovelace"), new Email(email), new UserPassword(password)));
        return result.getSuccess().orElseThrow().userId();
    }

    /** Sign the request as {@code id}: bearer token + a matching CSRF double-submit token for the write. */
    private <B extends AbstractMockHttpServletRequestBuilder<B>> B asUser(B builder, UUID id, String email) {
        return builder.header("Authorization", "Bearer " + tokenService.issue(new AuthenticatedUser(
                        id, new Email(email), "Ada", Role.CUSTOMER, null, false)))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private static String body(String currentPassword, String newPassword) {
        return "{\"currentPassword\":\"" + currentPassword + "\",\"newPassword\":\"" + newPassword + "\"}";
    }

    @Test
    void changesThePasswordWhenTheCurrentOneMatches() throws Exception {
        UUID id = registerEmailUser("change@example.com", "Password1");

        mockMvc.perform(asUser(post(PATH), id, "change@example.com")
                        .contentType(MediaType.APPLICATION_JSON).content(body("Password1", "Newpass1")))
                .andExpect(status().isNoContent());
    }

    @Test
    void rejectsAWrongCurrentPassword() throws Exception {
        UUID id = registerEmailUser("wrong@example.com", "Password1");

        mockMvc.perform(asUser(post(PATH), id, "wrong@example.com")
                        .contentType(MediaType.APPLICATION_JSON).content(body("Wrongpass1", "Newpass1")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsANewPasswordThatBreaksThePolicy() throws Exception {
        UUID id = registerEmailUser("weak@example.com", "Password1");

        mockMvc.perform(asUser(post(PATH), id, "weak@example.com")
                        .contentType(MediaType.APPLICATION_JSON).content(body("Password1", "short")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAnAnonymousCaller() throws Exception {
        mockMvc.perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON).content(body("Password1", "Newpass1"))
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().is4xxClientError());
    }
}
