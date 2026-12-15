package com.example.demo.security.internal.web;

import com.example.demo.customer.LocalePreferenceChanged;
import com.example.demo.language.Language;
import com.example.demo.security.CurrentUser;
import com.example.demo.security.UserRole;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.web.SelectedCurrency;
import com.example.demo.shared.web.SelectedLanguage;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code PUT /api/me/locale} — the storefront's "keep what my locale cookies say" nudge, the missing
 * publisher of {@link LocalePreferenceChanged}. The switcher writes the {@code lang}/{@code currency}
 * cookies synchronously; when a signed-in customer switches, the frontend calls this and the value rides the
 * SAME validated resolvers registration seeds from ({@link SelectedLanguage} web-active-or-empty,
 * {@link SelectedCurrency} active-sales-or-default) — no body, so no way to smuggle in a locale the cookies
 * do not carry. The {@code customer} module's listener syncs the profile off the event.
 *
 * <p>Only a customer publishes: a guest's choice lives in the cookies alone (replayed at registration), and
 * an admin or supplier has no customer profile to sync — for them this is a silent no-op rather than an
 * error, because the caller is a background fire-and-forget sync that has nothing to do with a 403.
 *
 * <p>Transactional so the event lands in Modulith's {@code event_publication} registry — an event published
 * outside a transaction never reaches an {@code @ApplicationModuleListener}.
 */
@RestController
class LocaleSyncController {

    private final ApplicationEventPublisher events;

    LocaleSyncController(ApplicationEventPublisher events) {
        this.events = events;
    }

    @PutMapping("/api/me/locale")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void sync(@CurrentUser UserRole actor, @SelectedLanguage Optional<Language> language,
            @SelectedCurrency Currency currency) {
        if (actor instanceof UserRole.CustomerRole customer) {
            events.publishEvent(new LocalePreferenceChanged(customer.id(), language.orElse(null), currency));
        }
    }
}
