package com.example.demo.shared.domain.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.language.Language;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Shared F2: {@link Translated} had identity equality, which broke every record embedding it and made Hibernate's
 * flush-time snapshot comparison report "changed" for a merely-loaded entity — spurious {@code UPDATE}s on every
 * read-write transaction touching a translated JSON or converted column.
 */
class TranslatedEqualityTest {

    private static Translated<String> of(Map<Language, String> values) {
        return new Translated<>(values);
    }

    /** Stands in for the ~60 persisted VOs and public contract records that nest a {@link Translated}. */
    private record Named(String slug, Translated<String> label) {
    }

    @Test
    void twoStructurallyIdenticalValuesAreEqual() {
        Translated<String> one = of(Map.of(Language.ENGLISH, "Dive", Language.GERMAN, "Tauchen"));
        Translated<String> other = of(Map.of(Language.ENGLISH, "Dive", Language.GERMAN, "Tauchen"));

        assertThat(one).isEqualTo(other).hasSameHashCodeAs(other);
    }

    @Test
    void insertionOrderDoesNotAffectEquality() {
        Map<Language, String> reversed = new LinkedHashMap<>();
        reversed.put(Language.GERMAN, "Tauchen");
        reversed.put(Language.ENGLISH, "Dive");

        assertThat(of(reversed)).isEqualTo(of(Map.of(Language.ENGLISH, "Dive", Language.GERMAN, "Tauchen")));
    }

    @Test
    void aDifferentTranslationIsNotEqual() {
        assertThat(of(Map.of(Language.ENGLISH, "Dive")))
                .isNotEqualTo(of(Map.of(Language.ENGLISH, "Snorkel")))
                .isNotEqualTo(of(Map.of(Language.ENGLISH, "Dive", Language.GERMAN, "Tauchen")));
    }

    @Test
    void anEmptyAndANullMapAreTheSameValue() {
        // The constructor normalises null to an empty map, so the two must not compare differently.
        assertThat(of(null)).isEqualTo(of(Map.of()));
    }

    @Test
    void aRecordEmbeddingItComparesByValue() {
        // The point of the fix: this is what change detection and Hibernate's dirty check rely on.
        assertThat(new Named("dive", of(Map.of(Language.ENGLISH, "Dive"))))
                .isEqualTo(new Named("dive", of(Map.of(Language.ENGLISH, "Dive"))));
    }

    @Test
    void itWorksAsAMapKeyAndInASet() {
        Map<Translated<String>, String> byLabel = new LinkedHashMap<>();
        byLabel.put(of(Map.of(Language.ENGLISH, "Dive")), "dive");

        assertThat(byLabel).containsKey(of(Map.of(Language.ENGLISH, "Dive")));
    }
}
