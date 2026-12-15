package com.example.demo.shared.domain.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.language.Language;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Round-trips a {@link Translated}{@code <String>} through the JSON-text converter. */
class TranslatedStringConverterTest {

    private final TranslatedStringConverter converter = new TranslatedStringConverter();

    @Test
    void roundTripsTranslationsThroughJson() {
        Translated<String> name = new Translated<>(Map.of(Language.ENGLISH, "Germany", Language.GERMAN, "Deutschland"));

        String json = converter.convertToDatabaseColumn(name);
        assertThat(json).contains("ENGLISH", "Germany", "GERMAN", "Deutschland");

        Translated<String> back = converter.convertToEntityAttribute(json);
        assertThat(back.get(Language.ENGLISH)).isEqualTo("Germany");
        assertThat(back.get(Language.GERMAN)).isEqualTo("Deutschland");
    }

    @Test
    void nullAndBlankRoundTripToNull() {
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isNull();
        assertThat(converter.convertToEntityAttribute("   ")).isNull();
    }
}
