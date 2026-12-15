package com.example.demo.transferref;

import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.UUID;

/**
 * The single write API for the {@code TransferExtra} aggregate (one use case per aggregate): an admin-curated
 * add-on a transfer can carry. Register an extra (translated title + description, physical size and a pax value)
 * and edit it — including its active state.
 *
 * <p>Editing follows the review-point shape (one {@link #update} covering a whole PATCH in one transaction),
 * replacing the earlier {@code updateContent} / {@code updateSpecs} / {@code changeState} triple whose
 * three-call composition could half-apply (F1).
 *
 * <p>The constraint annotations here mirror the web request records (REQUIRED language scope, non-negative
 * numbers — F3); they are documentation for non-web callers, while the hard guards live in the domain
 * ({@code Dimensions.of}, the aggregate's {@code paxValue} check).
 */
public interface TransferExtraUseCase {

    /**
     * Register a new (inactive) transfer extra; returns its generated id. The English title must be unique
     * among extras (case-insensitive) — a duplicate raises {@link TransferRefException.DuplicateTransferExtra}.
     */
    UUID create(Create command);

    /**
     * Edit an extra. PATCH semantics: every facet is optional and {@code null} leaves it untouched. A non-null
     * {@code title} replaces the content group (title + the given {@code description}); the four spec numbers
     * must come together — a partial group is rejected rather than silently dropped. One call, one
     * transaction (F1).
     */
    void update(Update command);

    record Create(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> title,
            Translated<String> description,
            @PositiveOrZero double length,
            @PositiveOrZero double width,
            @PositiveOrZero double height,
            @PositiveOrZero double paxValue) {
    }

    record Update(
            @NotNull UUID id,
            @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> title,
            Translated<String> description,
            @PositiveOrZero Double length,
            @PositiveOrZero Double width,
            @PositiveOrZero Double height,
            @PositiveOrZero Double paxValue,
            Boolean active) {
    }
}
