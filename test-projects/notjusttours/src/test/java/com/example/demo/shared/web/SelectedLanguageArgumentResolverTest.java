package com.example.demo.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.language.Language;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

/**
 * How the visitor's language is worked out at the API edge: the storefront's {@code lang} cookie is a
 * deliberate choice and outranks the browser's {@code Accept-Language}, and anything we do not speak resolves
 * to "unknown" rather than to a guess — signup stores this on the profile, so a wrong guess would follow the
 * customer into every email they ever get.
 */
class SelectedLanguageArgumentResolverTest {

    private final SelectedLanguageArgumentResolver resolver = new SelectedLanguageArgumentResolver();

    /** Resolves against a parameter declared as {@code Optional<Language>}, as the signup endpoints do. */
    private Optional<Language> resolve(String cookie, String acceptLanguage) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (cookie != null) {
            request.setCookies(new Cookie(SelectedLanguageArgumentResolver.COOKIE_NAME, cookie));
        }
        if (acceptLanguage != null) {
            request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, acceptLanguage);
        }
        MethodParameter parameter = MethodParameter.forExecutable(optionalParameter(), 0);
        @SuppressWarnings("unchecked")
        Optional<Language> resolved = (Optional<Language>) resolver.resolveArgument(
                parameter, null, new ServletWebRequest(request), null);
        return resolved;
    }

    private static java.lang.reflect.Method optionalParameter() {
        try {
            return Target.class.getDeclaredMethod("takesOptional", Optional.class);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unused")
    static class Target {
        void takesOptional(@SelectedLanguage Optional<Language> language) {
        }
    }

    @Test
    void theStorefrontCookieWins() {
        assertThat(resolve("de", "en-US,en;q=0.9")).contains(Language.GERMAN);
    }

    @Test
    void aRegionalTagResolvesToItsLanguage() {
        assertThat(resolve("de-DE", null)).contains(Language.GERMAN);
        assertThat(resolve(null, "cs-CZ")).contains(Language.CZECH);
    }

    @Test
    void theBrowserIsAskedOnlyWhenTheCookieIsAbsent() {
        assertThat(resolve(null, "ru-RU,ru;q=0.9,en;q=0.8")).contains(Language.RUSSIAN);
    }

    @Test
    void theBrowsersOwnRankingIsHonouredAndUnsupportedTagsAreSkipped() {
        // Slovak is not spoken here; the next-ranked tag is, so the visitor gets Czech rather than nothing
        assertThat(resolve(null, "sk-SK,cs;q=0.9,en;q=0.8")).contains(Language.CZECH);
    }

    @Test
    void anUnsupportedLanguageIsUnknownRatherThanAGuess() {
        assertThat(resolve("ja", null)).isEmpty();
        assertThat(resolve(null, "ja-JP,ko;q=0.9")).isEmpty();
    }

    @Test
    void anUnsupportedCookieStillFallsBackToTheBrowser() {
        assertThat(resolve("ja", "de-DE,de;q=0.9")).contains(Language.GERMAN);
    }

    @Test
    void sayingNothingResolvesToNothing() {
        assertThat(resolve(null, null)).isEmpty();
        assertThat(resolve("", "")).isEmpty();
    }

    @Test
    void aWildcardIsNotAPreference() {
        assertThat(resolve(null, "*")).isEmpty();
    }

    @Test
    void aMalformedHeaderIsSurvivedNotThrownOn() {
        assertThat(resolve(null, ";;;,,,q=")).isEmpty();
        assertThat(resolve(null, "de-")).contains(Language.GERMAN);
    }
}
