package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.SupportedLanguages;
import com.example.demo.shared.domain.i18n.TranslationLength;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;

/**
 * Per-language excursion title — English required, no blank translations, at most 150 chars each. A reusable
 * field input (register requires it; a patch can reuse the same shape). When present, {@code value} is required.
 */
public record TitleInput(
        @NotNull(message = "title is required")
        @RequiredLanguages(Language.ENGLISH)
        @SupportedLanguages
        @NoBlankTranslations
        @TranslationLength(max = 150)
        Translated<String> value) {
}