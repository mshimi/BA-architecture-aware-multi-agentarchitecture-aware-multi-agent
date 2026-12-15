package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.excursion.classification.CustomInfoItem;
import com.example.demo.catalog.internal.domain.excursion.classification.InfoKind;
import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.TranslationLength;
import jakarta.validation.constraints.NotNull;

/**
 * Body for authoring or re-authoring one of an excursion's own info lines: its section {@code kind} (INCLUSION /
 * EXCLUSION / WHAT_TO_BRING — a NOTICE is refused by the domain, notices stay shared references) and the
 * per-language {@code text}, validated at the edge the way a shared info item is (required languages, no blank
 * translation, at most {@value CustomInfoItem#MAX_LENGTH} characters each). Both fields are always required — an
 * update replaces the whole line, there is no partial patch of a two-field value.
 */
public record CustomInfoItemRequest(
        @NotNull(message = "kind is required") InfoKind kind,
        @NotNull(message = "text is required")
        @RequiredLanguages(scope = LanguageScope.REQUIRED)
        @NoBlankTranslations
        @TranslationLength(max = CustomInfoItem.MAX_LENGTH)
        Translated<String> text) {
}
