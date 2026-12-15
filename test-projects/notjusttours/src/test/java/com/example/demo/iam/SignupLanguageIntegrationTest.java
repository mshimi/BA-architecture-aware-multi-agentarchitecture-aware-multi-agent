package com.example.demo.iam;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.AuthenticateUserUseCase.RegisterWithEmail;
import com.example.demo.iam.AuthenticateUserUseCase.WithGoogle;
import com.example.demo.iam.internal.application.OAuthIdentityClient;
import com.example.demo.iam.internal.application.OAuthIdentityClient.OAuthIdentity;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * The language a visitor signed up in has to reach {@code UserRegistered} — that event is the only thing the
 * {@code customer} module gets, so a language dropped here is a language the customer profile never has, and
 * every email they receive defaults to English until they find the switcher themselves.
 *
 * <p>The social path is the one worth pinning: Google, Apple and Facebook tell us who somebody is but never
 * which language they were reading, so unless <em>we</em> carry it from our own request it is simply lost.
 */
@ApplicationModuleTest
@Transactional
class SignupLanguageIntegrationTest {

    @Autowired
    AuthenticateUserUseCase authenticate;

    @MockitoBean
    OAuthIdentityClient oauthClient;

    @Test
    void anEmailSignupCarriesItsLanguageOntoTheEvent(AssertablePublishedEvents events) {
        Result<AuthenticatedUser, IamException> result = authenticate.execute(new RegisterWithEmail(
                UserName.of("Anna", "Petrova"), new Email("anna@example.com"), new UserPassword("Password1"),
                Language.RUSSIAN, "EUR"));

        AuthenticatedUser authed = result.getSuccess().orElseThrow();
        assertThat(events).contains(IamEvent.UserRegistered.class)
                .matching(event -> event.userId().equals(authed.userId())
                        && event.preferredLanguage() == Language.RUSSIAN
                        && "EUR".equals(event.preferredCurrency()));
    }

    @Test
    void aSocialSignupCarriesItsLanguageToo(AssertablePublishedEvents events) {
        when(oauthClient.exchange(any(SignupSource.class), anyString()))
                .thenReturn(new OAuthIdentity("google-sub-" + UUID.randomUUID(), "greta@example.com", "Greta"));

        Result<AuthenticatedUser, IamException> result =
                authenticate.execute(new WithGoogle("auth-code", Language.GERMAN));

        AuthenticatedUser authed = result.getSuccess().orElseThrow();
        assertThat(authed.newlyRegistered()).isTrue();
        assertThat(events).contains(IamEvent.UserRegistered.class)
                .matching(event -> event.userId().equals(authed.userId())
                        && event.preferredLanguage() == Language.GERMAN);
    }

    @Test
    void aSignupThatNamesNoLanguageSaysSoRatherThanGuessing(AssertablePublishedEvents events) {
        Result<AuthenticatedUser, IamException> result = authenticate.execute(new RegisterWithEmail(
                UserName.of("Ada", "Lovelace"), new Email("ada-nolocale@example.com"),
                new UserPassword("Password1")));

        AuthenticatedUser authed = result.getSuccess().orElseThrow();
        // null, not ENGLISH: an assumed preference is indistinguishable from a chosen one afterwards
        assertThat(events).contains(IamEvent.UserRegistered.class)
                .matching(event -> event.userId().equals(authed.userId())
                        && event.preferredLanguage() == null);
    }
}
