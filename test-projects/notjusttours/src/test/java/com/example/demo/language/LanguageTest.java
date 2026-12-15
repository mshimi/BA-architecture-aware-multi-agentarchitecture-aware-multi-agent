package com.example.demo.language;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class LanguageTest {

    @Test
    void resolvesFromCodeCaseInsensitively() {
        assertThat(Language.fromCode("de")).isEqualTo(Language.GERMAN);
        assertThat(Language.fromCode("DE")).isEqualTo(Language.GERMAN);
    }

    @Test
    void rejectsUnknownCode() {
        assertThatThrownBy(() -> Language.fromCode("xx"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("xx");
    }

    @Test
    void directionIsConsistentWithRightToLeftFlag() {
        assertThat(Language.GERMAN.isRightToLeft()).isFalse();
        assertThat(Language.GERMAN.direction()).isEqualTo("ltr");
    }

    @Test
    void exposesDescriptiveAttributes() {
        Language german = Language.GERMAN;

        assertThat(german.code()).isEqualTo("de");
        assertThat(german.nameEnglish()).isEqualTo("German");
        assertThat(german.nameNative()).isEqualTo("Deutsch");
        assertThat(german.locale()).isEqualTo("de-DE");
        assertThat(german.flagEmoji()).isEqualTo("🇩🇪");
    }
}
