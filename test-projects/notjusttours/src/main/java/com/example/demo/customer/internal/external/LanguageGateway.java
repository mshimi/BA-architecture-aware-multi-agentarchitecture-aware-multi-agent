package com.example.demo.customer.internal.external;

import com.example.demo.language.Language;
import com.example.demo.language.LanguageQueries;
import com.example.demo.language.LanguageQueryInput;
import com.example.demo.language.LanguageView;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * The {@code customer} module's window onto {@code language}: which languages the storefront actually offers
 * right now.
 *
 * <p>{@link Language} is a compile-time enum of every language the platform can <em>speak</em>; whether one is
 * switched on for the web is runtime state an admin owns. A customer must not be able to park their profile on
 * a language that is off — every email they get would silently fall back to English, and nobody would connect
 * the two.
 *
 * <p>Anti-corruption boundary as elsewhere: nothing but {@link Language} (a shared reference enum) crosses back
 * out, so {@code LanguageView} never leaks into the customer module's own code.
 */
@Component("customerLanguageGateway")
public class LanguageGateway {

    private final LanguageQueries languages;

    LanguageGateway(LanguageQueries languages) {
        this.languages = languages;
    }

    /** Whether the storefront currently offers this language. False for {@code null}. */
    public boolean activeForWeb(Language language) {
        return language != null && webLanguages().contains(language);
    }

    /** Every language the storefront currently offers — the valid set a customer may choose from. */
    public Set<Language> webLanguages() {
        return languages.getAllLanguages(LanguageQueryInput.builder().enabledForWeb(true).build()).stream()
                .map(LanguageView::code)
                .collect(Collectors.toUnmodifiableSet());
    }
}
