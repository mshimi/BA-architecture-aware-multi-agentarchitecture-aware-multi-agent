package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.SupportedLanguages;
import com.example.demo.shared.domain.i18n.TranslationLength;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;

/**
 * Per-language long description — no blank translations, at most 5000 chars each. A reusable field input;
 * optional on the containing request, but when present {@code value} is required.
 */
public record LongDescriptionInput(
        @NotNull(message = "longDescription is required")
        @SupportedLanguages
        @NoBlankTranslations
        @TranslationLength(max = 5000)
        Translated<String> value) {
}