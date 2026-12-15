package com.example.demo.fulfilment.internal.queries.voucher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Guards roughly 840 hand-written strings.
 *
 * <p>A catalogue this size fails quietly: a missing Hungarian translation renders as English and looks like a
 * choice, and a Czech translator dropping a {@code {0}} is invisible to everyone who does not read Czech. Both are
 * caught here rather than by a customer holding the document.
 */
class VoucherLabelsTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");

    @ParameterizedTest
    @EnumSource(VoucherLabels.Key.class)
    @DisplayName("every key is translated in all twelve languages, with no blanks and no English fallbacks")
    void everyKeyIsTranslatedEverywhere(VoucherLabels.Key key) {
        Translated<String> translated = VoucherLabels.all().get(key);
        assertThat(translated).as("no copy registered for %s", key).isNotNull();

        assertSoftly(softly -> {
            for (Language language : Language.values()) {
                softly.assertThat(translated.getExact(language))
                        .as("%s is missing a %s translation — it would silently render in English", key, language)
                        .isPresent();
                softly.assertThat(translated.get(language).trim())
                        .as("%s is blank in %s", key, language)
                        .isNotEmpty();
            }
        });
    }

    @ParameterizedTest
    @EnumSource(VoucherLabels.Key.class)
    @DisplayName("every translation carries the same placeholders as the English original")
    void placeholdersSurviveTranslation(VoucherLabels.Key key) {
        Translated<String> translated = VoucherLabels.all().get(key);
        Set<String> expected = placeholders(translated.get(Language.ENGLISH));

        assertSoftly(softly -> {
            for (Language language : Language.values()) {
                softly.assertThat(placeholders(translated.get(language)))
                        .as("%s in %s must interpolate exactly what English does — a dropped or invented "
                                + "placeholder prints a hole or a literal brace", key, language)
                        .isEqualTo(expected);
            }
        });
    }

    @Test
    @DisplayName("substitution fills every placeholder and leaves no braces behind")
    void substitutionLeavesNoBraces() {
        assertSoftly(softly -> {
            for (Language language : Language.values()) {
                VoucherCopy copy = VoucherLabels.in(language);
                for (VoucherLabels.Key key : VoucherLabels.Key.values()) {
                    int count = placeholders(VoucherLabels.text(key, language)).size();
                    Object[] args = new Object[count];
                    for (int i = 0; i < count; i++) {
                        args[i] = "X" + i;
                    }
                    String filled = copy.t(key, args);
                    softly.assertThat(filled)
                            .as("%s in %s still has an unfilled placeholder", key, language)
                            .doesNotContain("{0}", "{1}", "{2}");
                }
            }
        });
    }

    @Test
    @DisplayName("substitutes by index, and does not treat an apostrophe as an escape")
    void substitutesByIndexAndKeepsApostrophes() {
        VoucherCopy french = VoucherLabels.in(Language.FRENCH);

        // MessageFormat would swallow everything after the apostrophe in "jusqu'à {0} passagers".
        assertThat(french.t(VoucherLabels.Key.VEHICLE_UP_TO, 6))
                .isEqualTo("jusqu'à 6 passagers");

        assertThat(VoucherLabels.in(Language.ENGLISH).t(VoucherLabels.Key.PARTY_CHILD_AGE, "Child 1", 7))
                .isEqualTo("Child 1 · age 7");
    }

    @Test
    @DisplayName("an unknown language falls back to English rather than failing")
    void unknownLanguageFallsBackToEnglish() {
        assertThat(VoucherLabels.in(null).t(VoucherLabels.Key.PASS_TITLE)).isEqualTo("Entry pass");
    }

    private static Set<String> placeholders(String text) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }
}
