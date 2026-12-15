package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.SupportedLanguages;
import com.example.demo.shared.domain.i18n.TranslationLength;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.Size;

/**
 * Meeting point — a per-language {@code description} (no blank translations, at most 500 chars each) plus a
 * non-translated {@code address} (at most 250 chars). A reusable field input; format-only, since presence and
 * the tie to the transfer requirement are enforced by the containing request's cross-field rule.
 */
public record MeetingPointInput(
        @SupportedLanguages
        @NoBlankTranslations
        @TranslationLength(max = 500)
        Translated<String> description,

        @Size(max = 250, message = "meetingPoint.address must not exceed 250 characters")
        String address) {
}