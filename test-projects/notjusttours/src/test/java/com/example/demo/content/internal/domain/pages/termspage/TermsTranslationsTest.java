package com.example.demo.content.internal.domain.pages.termspage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.Clause;
import com.example.demo.language.Language;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The terms are the contract, and {@code Translated#get} falls back to English silently — so an untranslated clause
 * does not break the page, it quietly serves a German-speaking consumer an English liability clause. That is exactly
 * the failure nobody notices, so it is asserted rather than eyeballed: <strong>every</strong> string of
 * {@link TermsClauses} must exist in <strong>every</strong> supported language.
 *
 * <p>The rest of the file guards the two things a hand-written translation gets wrong: a placeholder mistranslated
 * into prose (the page then prints {@code {email}} at the reader), and a link whose target was "translated" along
 * with its label (the reader lands on a 404 instead of the imprint).
 */
class TermsTranslationsTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");
    private static final Pattern LINK_TARGET = Pattern.compile("]\\((/[^)]*|mailto:[^)]*|tel:[^)]*)\\)");

    private static List<Clause> clauses() {
        return TermsClauses.defaults().clauses();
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

    /**
     * A translation that is byte-identical to English is a translation nobody wrote — the likeliest cause is a copied
     * map entry. English itself is skipped, and so is nothing else: even the contact clause, which is mostly
     * placeholders, has translated labels around them.
     */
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
     * Placeholders are substituted by the renderer against a fixed key set. A translated one is not substituted, so
     * the page prints the brace form at the reader; a dropped one silently loses the email address or the town whose
     * courts have jurisdiction. Both are caught by comparing the multiset against English.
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

    /** Link labels are translated; link targets are not. {@code /profile/credits} is not {@code /profil/kredite}. */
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
     * The one clause whose wording is load-bearing in more than one language: the "about" clause has to say English
     * is authoritative <em>and</em> preserve the mandatory-consumer-law carve-out, because a choice of authoritative
     * language that swallowed the carve-out would itself be an unfair term.
     */
    @Test
    void everyLanguageKeepsTheAuthoritativeEnglishCarveOut() {
        Clause about = clauses().getFirst();

        assertThat(about.body().get(Language.ENGLISH)).contains("English version");
        assertThat(about.body().get(Language.GERMAN))
                .contains("maßgeblich ist die englische Fassung")
                .contains("zwingendes Verbraucherrecht");
        assertThat(about.body().get(Language.FRENCH))
                .contains("la version anglaise s'applique")
                .contains("droit impératif de la consommation");
        assertThat(about.body().get(Language.RUSSIAN))
                .contains("английская версия")
                .contains("о защите потребителей");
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
