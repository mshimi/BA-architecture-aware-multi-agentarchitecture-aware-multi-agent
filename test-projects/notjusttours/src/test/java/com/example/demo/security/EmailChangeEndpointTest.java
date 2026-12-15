package com.example.demo.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticateUserUseCase;
import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.IamException;
import com.example.demo.iam.Role;
import com.example.demo.iam.internal.domain.token.Token;
import com.example.demo.iam.internal.domain.token.TokenRepository;
import com.example.demo.iam.internal.domain.token.TokenType;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.Instant;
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
 * The email-change web pair — {@code POST /api/account/change-email} (authenticated, CSRF'd, password
 * re-entered) and {@code POST /api/auth/email-change/confirm} (public: the link may be opened in a
 * browser with no session). What is pinned is the wiring the use-case tests cannot see: the account comes
 * from the token, a wrong password is a 401, a taken address a 409, an anonymous ask a 4xx — and the
 * confirm round-trip actually flips the row.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EmailChangeEndpointTest {

    private static final String REQUEST_PATH = "/api/account/change-email";
    private static final String CONFIRM_PATH = "/api/auth/email-change/confirm";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    AuthenticateUserUseCase authenticate;

    @Autowired
    UserRepository users;

    @Autowired
    TokenRepository tokens;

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

    private static String requestBody(String newEmail, String currentPassword) {
        return "{\"newEmail\":\"" + newEmail + "\",\"currentPassword\":\"" + currentPassword + "\"}";
    }

    @Test
    void aGoodAskIsAcceptedAndStampsThePendingAddress() throws Exception {
        UUID id = registerEmailUser("asker@example.com");

        mockMvc.perform(asUser(post(REQUEST_PATH), id, "asker@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody("new-asker@example.com", "Password1")))
                .andExpect(status().isNoContent());

        assertThat(users.findById(id).orElseThrow().pendingEmail()).isEqualTo("new-asker@example.com");
    }

    @Test
    void aWrongPasswordIs401AndATakenAddress409() throws Exception {
        UUID id = registerEmailUser("guard@example.com");
        registerEmailUser("held@example.com");

        mockMvc.perform(asUser(post(REQUEST_PATH), id, "guard@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody("new-guard@example.com", "Wrongpass1")))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(asUser(post(REQUEST_PATH), id, "guard@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody("held@example.com", "Password1")))
                .andExpect(status().isConflict());
    }

    @Test
    void anAnonymousCallerNeverReachesTheFlow() throws Exception {
        mockMvc.perform(post(REQUEST_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody("ghost@example.com", "Password1"))
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void theConfirmRoundTripFlipsTheRowAndABadTokenIs400() throws Exception {
        UUID id = registerEmailUser("flipper@example.com");
        User user = users.findById(id).orElseThrow();
        user.verifyEmail(); // only an ACTIVE account may land the move
        user.requestEmailChange(new com.example.demo.iam.internal.domain.user.Email("flipped@example.com"));
        users.save(user);
        Token.Issued issued = Token.issue(id, TokenType.EMAIL_CHANGE, Duration.ofHours(24), Instant.now());
        tokens.save(issued.token());

        mockMvc.perform(post(CONFIRM_PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + issued.rawValue() + "\"}"))
                .andExpect(status().isNoContent());
        assertThat(users.findById(id).orElseThrow().email().value()).isEqualTo("flipped@example.com");

        mockMvc.perform(post(CONFIRM_PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"not-a-real-token\"}"))
                .andExpect(status().isBadRequest());
    }
}
