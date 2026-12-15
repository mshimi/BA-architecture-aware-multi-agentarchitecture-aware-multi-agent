package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.internal.application.OAuthIdentityClient;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import com.example.demo.shared.inputs.UserPassword;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for {@link ManageCredentialsUseCase} over the reworked credential model — the feature
 * the child table exists for: link a provider, and signing in with it lands on the SAME account; unlink
 * it, and it stops; the last way in can never be removed. The provider exchange is mocked (the one
 * boundary that would otherwise need Google), everything else is real — handler, aggregate, JPA,
 * uniqueness.
 */
@ApplicationModuleTest
@Transactional
class AccountLinkingIntegrationTest {

    @Autowired
    AuthenticateUserUseCase authenticate;

    @Autowired
    ManageCredentialsUseCase credentials;

    @Autowired
    UserRepository users;

    @MockitoBean
    OAuthIdentityClient oauthClient;

    @Autowired
    jakarta.persistence.EntityManager em;

    /**
     * Model the request boundary inside the test's one transaction: flush what the last "request" wrote
     * and clear the persistence context, so the next step loads fresh managed state the way a real
     * separate request would. Without this, the linked credential lives in the session as the transient
     * original the merge cascade copied — and an unlink of THAT never reaches the database.
     */
    private void endOfRequest() {
        em.flush();
        em.clear();
    }

    private UUID registerActive(String email) {
        Result<AuthenticatedUser, IamException> result = authenticate.execute(new RegisterWithEmail(
                UserName.of("Ada", "Lovelace"), new Email(email), new UserPassword("Password1")));
        UUID id = result.getSuccess().orElseThrow().userId();
        User user = users.findById(id).orElseThrow();
        user.verifyEmail();
        users.save(user);
        return id;
    }

    private void googleAnswers(String code, String sub, String email) {
        when(oauthClient.exchange(eq(SignupSource.GOOGLE), eq(code)))
                .thenReturn(new OAuthIdentityClient.OAuthIdentity(sub, email, "Ada L"));
    }

    @Test
    void aLinkedProviderSignsInToTheSameAccount(AssertablePublishedEvents events) {
        UUID id = registerActive("linker@example.com");
        googleAnswers("code-1", "google-sub-1", "linker@gmail.com");

        Result<Void, IamException> linked = credentials.link(id, SignupSource.GOOGLE, "code-1");
        assertThat(linked.isSuccess()).isTrue();
        assertThat(events).contains(IamEvent.CredentialLinked.class)
                .matching(e -> e.userId().equals(id) && e.source() == SignupSource.GOOGLE);

        // The whole point: a Google sign-in now resolves the SAME account, not a new one and not a 409.
        Result<AuthenticatedUser, IamException> viaGoogle = authenticate.execute(
                new AuthenticateUserUseCase.WithGoogle("code-1", null));
        assertThat(viaGoogle.getSuccess().orElseThrow().userId()).isEqualTo(id);
        assertThat(viaGoogle.getSuccess().orElseThrow().newlyRegistered()).isFalse();

        // And the password way in still works beside it.
        assertThat(authenticate.execute(new AuthenticateUserUseCase.WithEmail(
                new Email("linker@example.com"), new UserPassword("Password1"))).isSuccess()).isTrue();
    }

    @Test
    void anIdentityAlreadyOnAnotherAccountRefusesTheLink() {
        UUID first = registerActive("first@example.com");
        UUID second = registerActive("second@example.com");
        googleAnswers("code-2", "google-sub-2", "shared@gmail.com");
        credentials.link(first, SignupSource.GOOGLE, "code-2");

        Result<Void, IamException> refused = credentials.link(second, SignupSource.GOOGLE, "code-2");

        assertThat(((Result.Failure<Void, IamException>) refused).error())
                .isInstanceOf(IamException.IdentityAlreadyLinked.class);
    }

    @Test
    void aSecondProviderCredentialOnTheSameAccountIsRefused() {
        UUID id = registerActive("greedy@example.com");
        googleAnswers("code-3", "google-sub-3", "one@gmail.com");
        googleAnswers("code-4", "google-sub-4", "two@gmail.com");
        credentials.link(id, SignupSource.GOOGLE, "code-3");

        Result<Void, IamException> refused = credentials.link(id, SignupSource.GOOGLE, "code-4");

        assertThat(((Result.Failure<Void, IamException>) refused).error())
                .isInstanceOf(IamException.IdentityAlreadyLinked.class);
    }

    @Test
    void unlinkingStopsTheProviderAndKeepsThePassword(AssertablePublishedEvents events) {
        UUID id = registerActive("undoer@example.com");
        googleAnswers("code-5", "google-sub-5", "undoer@gmail.com");
        credentials.link(id, SignupSource.GOOGLE, "code-5");
        endOfRequest();

        Result<Void, IamException> unlinked = credentials.unlink(id, SignupSource.GOOGLE);
        endOfRequest();

        assertThat(unlinked.isSuccess()).isTrue();
        assertThat(events).contains(IamEvent.CredentialUnlinked.class).matching(e -> e.userId().equals(id));
        // The Google way in is gone (a fresh sign-in with that identity now REGISTERS a new account —
        // the subject no longer resolves this one)...
        assertThat(users.findByProviderUserId(SignupSource.GOOGLE, "google-sub-5")).isEmpty();
        // ...and the password still works.
        assertThat(authenticate.execute(new AuthenticateUserUseCase.WithEmail(
                new Email("undoer@example.com"), new UserPassword("Password1"))).isSuccess()).isTrue();
    }

    @Test
    void theLastWayInCannotBeRemoved() {
        // A Google-born account holds exactly one credential — unlinking it would be a lockout.
        googleAnswers("code-6", "google-sub-6", "solo@gmail.com");
        Result<AuthenticatedUser, IamException> registered = authenticate.execute(
                new AuthenticateUserUseCase.WithGoogle("code-6", null));
        UUID id = registered.getSuccess().orElseThrow().userId();

        Result<Void, IamException> refused = credentials.unlink(id, SignupSource.GOOGLE);

        assertThat(((Result.Failure<Void, IamException>) refused).error())
                .isInstanceOf(IamException.LastSignInMethod.class);
        assertThat(users.findByProviderUserId(SignupSource.GOOGLE, "google-sub-6")).isPresent();
    }

    @Test
    void unlinkingWhatWasNeverLinkedIsAQuietSuccess() {
        UUID id = registerActive("calm@example.com");

        assertThat(credentials.unlink(id, SignupSource.GOOGLE).isSuccess()).isTrue();
    }

    @Test
    void theListNamesEveryWayInOldestFirst() {
        UUID id = registerActive("lister@example.com");
        googleAnswers("code-7", "google-sub-7", "lister@gmail.com");
        credentials.link(id, SignupSource.GOOGLE, "code-7");

        var methods = credentials.list(id);

        assertThat(methods).hasSize(2);
        assertThat(methods.getFirst().source()).isEqualTo(SignupSource.EMAIL);
        assertThat(methods.getFirst().linkedAt()).isNull(); // born with it
        assertThat(methods.get(1).source()).isEqualTo(SignupSource.GOOGLE);
        assertThat(methods.get(1).providerEmail()).isEqualTo("lister@gmail.com");
        assertThat(methods.get(1).linkedAt()).isNotNull();
    }

    @Test
    void aPasswordIsNeitherLinkedNorUnlinkedHere() {
        UUID id = registerActive("guarded@example.com");

        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> credentials.link(id, SignupSource.EMAIL, "whatever"));
        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> credentials.unlink(id, SignupSource.EMAIL));
    }

    @Test
    void deletionScrubsEveryCredentialRow() {
        UUID id = registerActive("leaver@example.com");
        googleAnswers("code-8", "google-sub-8", "leaver@gmail.com");
        credentials.link(id, SignupSource.GOOGLE, "code-8");
        endOfRequest();

        User user = users.findById(id).orElseThrow();
        user.delete(java.time.Instant.now());
        users.save(user);
        endOfRequest();

        assertThat(users.findById(id).orElseThrow().credentials().all()).isEmpty();
        assertThat(users.findByProviderUserId(SignupSource.GOOGLE, "google-sub-8")).isEmpty();
    }
}
