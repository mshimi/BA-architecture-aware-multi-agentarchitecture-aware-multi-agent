package com.example.demo.excursionref;

import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/**
 * The single write API for the {@code ReviewPoint} aggregate (one use case per aggregate): an admin-defined
 * rating topic (food, guide, boat…) the post-booking review form renders a star row for. Carries a
 * translatable label, an icon key and a unique slug (derived from the English label).
 *
 * <p>Improvement over the source: label and icon are edited together in one {@code update} (the source had
 * separate translation/metadata flows); the {@code is_system} protection flag is dropped (no seeded rows).
 *
 * <p>Input validation is enforced at the web edge; the constraint annotations here document the contract
 * for non-web callers and mirror the admin request records ({@code REQUIRED} language scope — A3).
 */
public interface ReviewPointUseCase {

    /** Register a new (inactive) review point; returns its generated id. */
    UUID create(Create command);

    /** Replace the translated label and icon key. */
    void update(Update command);

    void changeState(ChangeState command);

    /** Re-position the point in the admin/storefront ordering. */
    void changeSortOrder(ChangeSortOrder command);

    /**
     * Re-sequence the WHOLE list in one transaction: the ids get positions 0..n-1 in list order. The list must be
     * a permutation of every point (active and inactive) — anything else is
     * {@link ExcursionRefException.InvalidReorder}. One batch event, not one per row.
     */
    void reorder(Reorder command);

    /** @param sortOrder the position, or {@code null} to append after the current last one */
    record Create(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> label,
            String iconKey,
            Integer sortOrder,
            String createdBy) {
    }

    record Update(
            @NotNull UUID id,
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> label,
            String iconKey) {
    }

    record ChangeState(@NotNull UUID id, boolean active) {
    }

    record ChangeSortOrder(@NotNull UUID id, int sortOrder) {
    }

    record Reorder(@NotNull List<@NotNull UUID> ids) {
    }
}
