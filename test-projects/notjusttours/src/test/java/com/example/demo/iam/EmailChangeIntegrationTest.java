package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.ChangeEmailUseCase.Confirm;
import com.example.demo.iam.ChangeEmailUseCase.Request;
import com.example.demo.iam.internal.domain.token.Token;
import com.example.demo.iam.internal.domain.token.TokenRepository;
import com.example.demo.iam.internal.domain.token.TokenType;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for {@link ChangeEmailUseCase} — {@code PasswordResetIntegrationTest}'s sibling, for
 * the sibling flow: requesting stamps the pending address and publishes a ~24h confirmation token for the
 * NEW mailbox; confirming lands the move, cuts every session and publishes {@code UserEmailChanged};
 * everything that can be wrong (wrong password, OAuth account, taken address, spent token, raced
 * registration, suspended account) refuses with its own typed error.
 */
@ApplicationModuleTest
@Transactional
class EmailChangeIntegrationTest {

    @Autowired
    AuthenticateUserUseCase authenticate;

    @Autowired
    ChangeEmailUseCase changeEmail;

    @Autowired
    TokenRepository tokens;

    @Autowired
    UserRepository users;

    private UUID registerActive(String email) {
        Result<AuthenticatedUser, IamException> result = authenticate.execute(new RegisterWithEmail(
                UserName.of("Ada", "Lovelace"), new Email(email), new UserPassword("Password1")));
        UUID id = result.getSuccess().orElseThrow().userId();
        User user = users.findById(id).orElseThrow();
        user.verifyEmail(); // only an ACTIVE account can sign in, so only an ACTIVE one reaches the flow
        users.save(user);
        return id;
    }

    @Test
    void requestStampsThePendingAddressAndPublishesA24hTokenForTheNewMailbox(AssertablePublishedEvents events) {
        UUID id = registerActive("mover@example.com");

        Result<Void, IamException> result = changeEmail.execute(new Request(
                id, new Email("new-mover@example.com"), new UserPassword("Password1")));

        assertThat(result.isSuccess()).isTrue();
        assertThat(users.findById(id).orElseThrow().pendingEmail()).isEqualTo("new-mover@example.com");
        assertThat(users.findById(id).orElseThrow().email().value()).isEqualTo("mover@example.com");
        assertThat(events).contains(IamEvent.UserEmailChangeRequested.class)
                .matching(e -> e.newEmail().value().equals("new-mover@example.com"))
                .matching(e -> e.expiresAt().isAfter(Instant.now().plus(Duration.ofHours(23)))
                        && e.expiresAt().isBefore(Instant.now().plus(Duration.ofHours(25))));
    }

    @Test
    void requestRefusesAWrongPasswordAndATakenAddress() {
        UUID id = registerActive("careful@example.com");
        registerActive("occupied@example.com");

        Result<Void, IamException> wrongPassword = changeEmail.execute(new Request(
                id, new Email("new-careful@example.com"), new UserPassword("Wrongpass1")));
        assertThat(((Result.Failure<Void, IamException>) wrongPassword).error())
                .isInstanceOf(IamException.InvalidCredentials.class);

        Result<Void, IamException> taken = changeEmail.execute(new Request(
                id, new Email("occupied@example.com"), new UserPassword("Password1")));
        assertThat(((Result.Failure<Void, IamException>) taken).error())
                .isInstanceOf(IamException.EmailAlreadyRegistered.class);

        assertThat(users.findById(id).orElseThrow().pendingEmail()).isNull();
    }

    @Test
    void askingForTheAddressTheAccountAlreadyHasClearsAnyPendingMove(AssertablePublishedEvents events) {
        UUID id = registerActive("settled@example.com");
        changeEmail.execute(new Request(id, new Email("elsewhere@example.com"), new UserPassword("Password1")));
        assertThat(users.findById(id).orElseThrow().pendingEmail()).isEqualTo("elsewhere@example.com");

        Result<Void, IamException> result = changeEmail.execute(new Request(
                id, new Email("settled@example.com"), new UserPassword("Password1")));

        assertThat(result.isSuccess()).isTrue();
        assertThat(users.findById(id).orElseThrow().pendingEmail()).isNull();
    }

    @Test
    void confirmLandsTheMoveCutsSessionsAndFlipsTheSignInIdentity(AssertablePublishedEvents events) {
        UUID id = registerActive("landing@example.com");
        changeEmail.execute(new Request(id, new Email("landed@example.com"), new UserPassword("Password1")));
        Token.Issued issued = Token.issue(id, TokenType.EMAIL_CHANGE, Duration.ofHours(24), Instant.now());
        tokens.save(issued.token());

        Result<Void, IamException> confirm = changeEmail.execute(new Confirm(issued.rawValue()));

        assertThat(confirm.isSuccess()).isTrue();
        User user = users.findById(id).orElseThrow();
        assertThat(user.email().value()).isEqualTo("landed@example.com");
        assertThat(user.pendingEmail()).isNull();
        assertThat(user.sessionsNotBefore()).isNotNull(); // every standing JWT carries the old address — dead
        assertThat(events).contains(IamEvent.UserEmailChanged.class)
                .matching(e -> e.previousEmail().equals("landing@example.com")
                        && e.newEmail().equals("landed@example.com"));

        // The sign-in identity actually flipped: the new address authenticates, the old one is nobody.
        assertThat(authenticate.execute(new AuthenticateUserUseCase.WithEmail(
                new Email("landed@example.com"), new UserPassword("Password1"))).isSuccess()).isTrue();
        assertThat(authenticate.execute(new AuthenticateUserUseCase.WithEmail(
                new Email("landing@example.com"), new UserPassword("Password1"))).isSuccess()).isFalse();

        // Once means once — the same link confirms nothing a second time.
        Result<Void, IamException> again = changeEmail.execute(new Confirm(issued.rawValue()));
        assertThat(((Result.Failure<Void, IamException>) again).error())
                .isInstanceOf(IamException.InvalidToken.class);
    }

    @Test
    void aReplacedAskLandsTheLatestPendingWhicheverLinkArrives() {
        UUID id = registerActive("fickle@example.com");
        changeEmail.execute(new Request(id, new Email("first@example.com"), new UserPassword("Password1")));
        Token.Issued firstLink = Token.issue(id, TokenType.EMAIL_CHANGE, Duration.ofHours(24), Instant.now());
        tokens.save(firstLink.token());
        changeEmail.execute(new Request(id, new Email("second@example.com"), new UserPassword("Password1")));

        Result<Void, IamException> confirm = changeEmail.execute(new Confirm(firstLink.rawValue()));

        // The old link still proves possession of A mailbox the account mailed — but it applies what is
        // CURRENTLY pending, so only the latest ask can land.
        assertThat(confirm.isSuccess()).isTrue();
        assertThat(users.findById(id).orElseThrow().email().value()).isEqualTo("second@example.com");
    }

    @Test
    void aRegistrationThatRacedTheTokenWindowRefusesTheMoveAndClearsTheAsk() {
        UUID id = registerActive("racer@example.com");
        changeEmail.execute(new Request(id, new Email("contested@example.com"), new UserPassword("Password1")));
        Token.Issued issued = Token.issue(id, TokenType.EMAIL_CHANGE, Duration.ofHours(24), Instant.now());
        tokens.save(issued.token());
        registerActive("contested@example.com"); // someone registered the address inside the 24h window

        Result<Void, IamException> confirm = changeEmail.execute(new Confirm(issued.rawValue()));

        assertThat(((Result.Failure<Void, IamException>) confirm).error())
                .isInstanceOf(IamException.EmailAlreadyRegistered.class);
        User user = users.findById(id).orElseThrow();
        assertThat(user.email().value()).isEqualTo("racer@example.com");
        assertThat(user.pendingEmail()).isNull(); // not left pointing at an address it can never have
    }

    @Test
    void anOAuthAccountIsRefusedItsAddressIsAContactDetail() {
        // No real provider round-trip needed: registerWithOAuth builds the aggregate the flow must refuse.
        User social = User.registerWithOAuth(SignupSource.GOOGLE, "sub-123",
                new com.example.demo.iam.internal.domain.user.Email("social@example.com"),
                com.example.demo.iam.internal.domain.user.UserName.of(UserName.of("Ada", "Lovelace")));
        users.save(social);

        Result<Void, IamException> result = changeEmail.execute(new Request(
                social.id(), new Email("elsewhere@example.com"), new UserPassword("Password1")));

        assertThat(((Result.Failure<Void, IamException>) result).error())
                .isInstanceOf(IamException.NotAPasswordAccount.class);
    }
}
