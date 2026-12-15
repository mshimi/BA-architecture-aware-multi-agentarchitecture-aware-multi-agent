package com.example.demo.language.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.language.Language;
import org.junit.jupiter.api.Test;

/**
 * Pure unit tests for the {@link AppLanguage} aggregate. The aggregate exposes no getters, so state
 * is asserted indirectly through the activation invariant and idempotent no-ops (no exception).
 */
class AppLanguageTest {

    private static AppLanguage registered() {
        return AppLanguage.register(Language.GERMAN, 1, "test-admin");
    }

    /** A language in the most common working state: service on, web off. */
    private static AppLanguage serviceEnabled() {
        AppLanguage language = registered();
        language.activateForService();
        return language;
    }

    @Test
    void freshlyRegisteredLanguageStartsInactiveEverywhere() {
        AppLanguage language = registered();

        // Registration seeds the language inactive (mirroring the Go migrations): web activation is
        // refused until an admin explicitly enables service first.
        assertThatThrownBy(language::activateForWeb)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("services");
    }

    @Test
    void serviceEnabledLanguageCanBeActivatedForWeb() {
        AppLanguage language = serviceEnabled();

        assertThatCode(language::activateForWeb).doesNotThrowAnyException();
    }

    @Test
    void webCannotBeActivatedWhileServiceIsDisabled() {
        AppLanguage language = serviceEnabled();
        language.deactivateService();

        assertThatThrownBy(language::activateForWeb)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("services");
    }

    @Test
    void repeatedActivationsAndNoOpDeactivationsAreIdempotent() {
        AppLanguage language = serviceEnabled();

        assertThatCode(() -> {
            language.activateForService(); // already enabled — no-op
            language.activateForService();
            language.deactivateWeb();       // web is off — no-op
        }).doesNotThrowAnyException();
    }

    @Test
    void freshlyRegisteredLanguageIsNotRequired() {
        assertThat(registered().isRequired()).isFalse();
    }

    @Test
    void activatingWebForcesRequiredOn() {
        AppLanguage language = serviceEnabled(); // service on, web off

        language.activateForWeb();

        assertThat(language.isRequired()).isTrue();
    }

    @Test
    void canBeRequiredWhileOnServiceButOffWeb() {
        AppLanguage language = serviceEnabled(); // service on, web off

        language.markRequired();

        assertThat(language.isRequired()).isTrue();
    }

    @Test
    void cannotBeRequiredWhileServiceDisabled() {
        AppLanguage language = registered(); // service never enabled

        assertThatThrownBy(language::markRequired)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("service");
    }

    @Test
    void cannotBeUnmarkedWhileEnabledForWeb() {
        AppLanguage language = serviceEnabled();
        language.activateForWeb(); // forces required on

        assertThatThrownBy(language::unmarkRequired)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("web");
    }

    @Test
    void deactivatingWebKeepsRequiredButThenItCanBeUnmarked() {
        AppLanguage language = serviceEnabled();
        language.activateForWeb();

        language.deactivateWeb();
        assertThat(language.isRequired()).isTrue(); // off the web, still required (service is on)

        language.unmarkRequired();
        assertThat(language.isRequired()).isFalse();
    }

    @Test
    void deactivatingServiceClearsRequired() {
        AppLanguage language = serviceEnabled();
        language.markRequired();

        language.deactivateService();

        assertThat(language.isRequired()).isFalse();
    }
}
