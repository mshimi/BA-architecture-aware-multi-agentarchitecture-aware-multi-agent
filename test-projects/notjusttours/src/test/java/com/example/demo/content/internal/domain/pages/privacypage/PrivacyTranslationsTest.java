package com.example.demo.content.internal.domain.pages.privacypage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.Clause;
import com.example.demo.language.Language;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The privacy policy is a statement of what a controller actually does, and {@code Translated#get} falls back to
 * English <em>silently</em> — so an untranslated clause does not break the page, it quietly serves a German reader an
 * English rights clause and nothing complains. That is asserted rather than eyeballed: <strong>every</strong> string
 * of {@link PrivacyClauses} exists in <strong>every</strong> supported language.
 *
 * <p>The rest guards what a hand-written translation gets wrong. A placeholder turned into prose prints
 * {@code {privacyEmail}} at the reader; a "translated" link target sends them to a 404 instead of the imprint; and a
 * supervisory authority whose name was localised cannot be found by the person trying to complain to it.
 */
class PrivacyTranslationsTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");
    private static final Pattern LINK_TARGET = Pattern.compile("]\\((/[^)]*|mailto:[^)]*|tel:[^)]*)\\)");

    private static List<Clause> clauses() {
        return PrivacyClauses.defaults().clauses();
    }

    @Test
    void everyClauseCarriesEveryLanguage() {
        for (Clause clause : clauses()) {
            for (Language language : Language.values()) {
                assertThat(clause.heading().getExact(language))
                        .as("heading of #%s in %s", clause.anchor(), language)
                        .isPresent();
                assertThat(clause.body().getExact(language))
                        .as("body of #%s in %s", clause.anchor(), language)
                        .isPresent();
                if (clause.callout() != null) {
                    assertThat(clause.callout().title().getExact(language))
                            .as("callout title of #%s in %s", clause.anchor(), language)
                            .isPresent();
                    assertThat(clause.callout().body().getExact(language))
                            .as("callout body of #%s in %s", clause.anchor(), language)
                            .isPresent();
                }
            }
        }
    }

    /** A translation byte-identical to the English is one nobody wrote — most likely a copied map entry. */
    @Test
    void noTranslationIsJustTheEnglishAgain() {
        for (Clause clause : clauses()) {
            for (Language language : Language.values()) {
                if (language == Language.ENGLISH) {
                    continue;
                }
                assertThat(clause.body().get(language))
                        .as("body of #%s in %s is a copy of the English", clause.anchor(), language)
                        .isNotEqualTo(clause.body().get(Language.ENGLISH));
            }
        }
    }

    /**
     * Placeholders are substituted by the renderer against a fixed key set. A translated one is never substituted, so
     * the page prints the brace form; a dropped one silently loses the mailbox a data-subject request has to go to.
     */
    @Test
    void placeholdersSurviveTranslationUnchanged() {
        for (Clause clause : clauses()) {
            List<String> english = tokens(PLACEHOLDER, clause.body().get(Language.ENGLISH));
            for (Language language : Language.values()) {
                assertThat(tokens(PLACEHOLDER, clause.body().get(language)))
                        .as("placeholders in body of #%s in %s", clause.anchor(), language)
                        .containsExactlyInAnyOrderElementsOf(english);
            }
        }
    }

    /** Link labels are translated; link targets are not. {@code /imprint} is not {@code /impressum}. */
    @Test
    void linkTargetsSurviveTranslationUnchanged() {
        for (Clause clause : clauses()) {
            List<String> english = tokens(LINK_TARGET, clause.body().get(Language.ENGLISH));
            for (Language language : Language.values()) {
                assertThat(tokens(LINK_TARGET, clause.body().get(language)))
                        .as("link targets in body of #%s in %s", clause.anchor(), language)
                        .containsExactlyInAnyOrderElementsOf(english);
            }
        }
    }

    /**
     * The two facts a reader may have to act on. The authority's name is the string they will search for, so it stays
     * German in all twelve — a localised "State Commissioner for Data Protection of North Rhine-Westphalia" is not
     * findable. The one-month deadline is the GDPR Art. 12(3) promise and must not be lost or changed in translation.
     */
    private static final Map<Language, String> MONTH = new EnumMap<>(Map.ofEntries(
            Map.entry(Language.ENGLISH, "month"), Map.entry(Language.GERMAN, "Monats"),
            Map.entry(Language.RUSSIAN, "месяц"), Map.entry(Language.ITALIAN, "mese"),
            Map.entry(Language.DUTCH, "maand"), Map.entry(Language.POLISH, "miesiąc"),
            Map.entry(Language.UKRAINIAN, "місяц"), Map.entry(Language.SPANISH, "mes"),
            Map.entry(Language.CZECH, "měsíc"), Map.entry(Language.ROMANIAN, "lună"),
            Map.entry(Language.HUNGARIAN, "hónap"), Map.entry(Language.FRENCH, "mois")));

    @Test
    void everyLanguageKeepsTheAuthorityNameAndTheResponseDeadline() {
        Clause rights = clauses().stream()
                .filter(c -> c.anchor().equals("your-rights"))
                .findFirst()
                .orElseThrow();

        for (Language language : Language.values()) {
            // Asserted on the undeclined tail rather than the whole name: German puts the authority in the dative
            // ("der Landesbeauftragten für …"), which is correct German and would fail a nominative match.
            assertThat(rights.body().get(language))
                    .as("supervisory authority named in %s", language)
                    .contains("Datenschutz und Informationsfreiheit Nordrhein-Westfalen")
                    .contains("LDI NRW");
            // The word is asserted per language rather than as one alternation regex: an alternation of a dozen
            // short stems matches almost any prose, so it would pass whether or not the deadline was translated.
            assertThat(rights.callout().body().get(language))
                    .as("Art. 12(3) one-month deadline stated in %s", language)
                    .contains(MONTH.get(language));
        }
    }

    /**
     * The postal address was removed from this page on purpose: {@code {street}} and friends are empty strings, so
     * they rendered as a blank block, and the address belongs in the imprint once rather than in three documents that
     * can drift. A translation that helpfully re-adds a placeholder would bring the gap back.
     */
    @Test
    void noLanguageReintroducesTheEmptyAddressPlaceholders() {
        for (Clause clause : clauses()) {
            for (Language language : Language.values()) {
                assertThat(clause.body().get(language))
                        .as("address placeholders in #%s in %s", clause.anchor(), language)
                        .doesNotContain("{street}")
                        .doesNotContain("{postalCode}")
                        .doesNotContain("{city}")
                        .doesNotContain("{region}")
                        .doesNotContain("{country}");
            }
        }
    }

    private static List<String> tokens(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        List<String> found = new ArrayList<>();
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }
}
