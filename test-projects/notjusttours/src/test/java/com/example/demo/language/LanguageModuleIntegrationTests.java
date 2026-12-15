package com.example.demo.language;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.language.internal.domain.AppLanguageRepository;
import com.example.demo.language.internal.domain.LanguageAlreadyRegistered;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.AssertablePublishedEvents;

/**
 * Integration tests for the {@code language} module, bootstrapped standalone against the shared
 * Testcontainers Postgres. They drive the real use-case handlers (command → aggregate → repository →
 * events) and assert both persistence and the published domain events.
 *
 * <p>Each test uses a distinct {@link Language} so the shared database never hits a primary-key clash
 * across methods — and every test cleans the table it wrote, because these commits are real and the
 * database outlives this class: a language left web-enabled here becomes a <em>required</em> language
 * for every later test class, silently failing any {@code @RequiredLanguages} payload that only
 * carries English (that is exactly how the transferref admin tests once broke).
 */
@ApplicationModuleTest
class LanguageModuleIntegrationTests {

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        // Committed for real (module listeners need commits) — restore the empty-table baseline.
        jdbc.update("delete from languages");
    }

    @Autowired
    RegisterLanguageUseCase register;

    @Autowired
    ManageWebActivationUseCase web;

    @Autowired
    ManageServiceActivationUseCase service;

    @Autowired
    AppLanguageRepository repository;

    @Autowired
    LanguageQueries queries;

    @Autowired
    LanguageAdminQueries adminQueries;

    @Test
    void registeringPublishesEventAndPersistsInactiveEverywhere(AssertablePublishedEvents events) {
        register.execute(new LanguageCommands.LanguageRegistration(Language.GERMAN, 1, "admin"));

        assertThat(events).contains(LanguageEvent.Registered.class)
                .matching(event -> event.language() == Language.GERMAN);
        assertThat(repository.findByCode(Language.GERMAN)).isPresent();

        // F3: registration seeds the language inactive (matching the Registered event's contract and
        // the Go migrations) — service must be enabled explicitly before anything else.
        LanguageView.Detail fresh = adminQueries.getAllInDb().stream()
                .filter(detail -> detail.code() == Language.GERMAN)
                .findFirst()
                .orElseThrow();
        assertThat(fresh.enabledForService()).isFalse();
        assertThat(fresh.enabledForWeb()).isFalse();
    }

    @Test
    void activatingWebPublishesEnabledForWeb(AssertablePublishedEvents events) {
        register.execute(new LanguageCommands.LanguageRegistration(Language.FRENCH, 2, "admin"));
        service.execute(new LanguageCommands.ServiceActivation(Language.FRENCH));

        web.execute(new LanguageCommands.WebActivation(Language.FRENCH));

        assertThat(events).contains(LanguageEvent.EnabledForWeb.class)
                .matching(event -> event.language() == Language.FRENCH);
    }

    @Test
    void deactivatingServiceCascadesWebOff(AssertablePublishedEvents events) {
        register.execute(new LanguageCommands.LanguageRegistration(Language.SPANISH, 3, "admin"));
        service.execute(new LanguageCommands.ServiceActivation(Language.SPANISH));
        web.execute(new LanguageCommands.WebActivation(Language.SPANISH));

        service.execute(new LanguageCommands.ServiceDeactivation(Language.SPANISH));

        assertThat(events).contains(LanguageEvent.DisabledForWeb.class)
                .matching(event -> event.language() == Language.SPANISH);
        assertThat(events).contains(LanguageEvent.DisabledForService.class)
                .matching(event -> event.language() == Language.SPANISH);
    }

    @Test
    void getAllLanguagesProjectsAndFiltersByWebActivation(org.springframework.modulith.test.Scenario scenario) {
        register.execute(new LanguageCommands.LanguageRegistration(Language.DUTCH, 9, "admin"));
        service.execute(new LanguageCommands.ServiceActivation(Language.DUTCH));

        // The cache invalidation rides an ASYNC module listener, so the query after the activation must
        // WAIT for it — the old immediate read raced the listener and lost on a slow machine.
        scenario.stimulate(() -> web.execute(new LanguageCommands.WebActivation(Language.DUTCH)))
                .andWaitForStateChange(
                        () -> queries.getAllLanguages(LanguageQueryInput.builder().enabledForWeb(true).build()),
                        webLanguages -> !webLanguages.isEmpty())
                .andVerify(webLanguages ->
                        assertThat(webLanguages).extracting(LanguageView::code).contains(Language.DUTCH));
    }

    @Test
    void adminGetAllInDbReturnsOnlyPersistedLanguagesNotThePaddedEnumSet() {
        register.execute(new LanguageCommands.LanguageRegistration(Language.POLISH, 7, "admin"));

        List<Language> inDb = adminQueries.getAllInDb().stream().map(LanguageView.Detail::code).toList();

        assertThat(inDb).contains(Language.POLISH);        // persisted → present
        assertThat(inDb).doesNotContain(Language.RUSSIAN); // never registered → absent (cache would pad it in)
    }

    @Test
    void adminRegisterableExcludesPersistedAndIncludesAbsent() {
        register.execute(new LanguageCommands.LanguageRegistration(Language.UKRAINIAN, 8, "admin"));

        List<Language> registerable = adminQueries.getRegisterable();

        assertThat(registerable).doesNotContain(Language.UKRAINIAN); // already in the database
        assertThat(registerable).contains(Language.RUSSIAN);         // not yet registered
    }

    @Test
    void refusesWebActivationWhenServiceIsDisabled() {
        register.execute(new LanguageCommands.LanguageRegistration(Language.ITALIAN, 4, "admin"));
        service.execute(new LanguageCommands.ServiceDeactivation(Language.ITALIAN));

        assertThatThrownBy(() -> web.execute(new LanguageCommands.WebActivation(Language.ITALIAN)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void reRegisteringIsRefusedAndLeavesTheLiveRowAlone() {
        // F1: the @Id is the enum, so a rebuilt aggregate is never "new" and save() merged. Re-posting a code
        // reset the live row to the factory defaults — enabledForWeb=false, sortOrder=0 — silently dropping the
        // language from the storefront switcher, with only a Registered event (never DisabledForWeb) to show for it.
        register.execute(new LanguageCommands.LanguageRegistration(Language.CZECH, 7, "admin"));
        service.execute(new LanguageCommands.ServiceActivation(Language.CZECH));
        web.execute(new LanguageCommands.WebActivation(Language.CZECH));

        assertThatThrownBy(() -> register.execute(
                new LanguageCommands.LanguageRegistration(Language.CZECH, 99, "someone-else")))
                .isInstanceOf(LanguageAlreadyRegistered.class);

        LanguageView.Detail live = adminQueries.getAllInDb().stream()
                .filter(detail -> detail.code() == Language.CZECH)
                .findFirst()
                .orElseThrow();
        assertThat(live.enabledForWeb()).as("still on the storefront").isTrue();
        assertThat(live.sortOrder()).as("ordering untouched by the rejected re-registration").isEqualTo(7);
    }
}
