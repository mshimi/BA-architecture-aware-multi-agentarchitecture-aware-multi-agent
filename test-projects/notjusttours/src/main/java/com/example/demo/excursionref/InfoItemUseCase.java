package com.example.demo.excursionref;

import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/**
 * The single write API for the {@code InfoItem} aggregate (one use case per aggregate): an admin-defined,
 * reusable translatable phrase of a given {@link InfoType} (inclusion / exclusion / what-to-bring / notice)
 * that suppliers assign to excursions.
 *
 * <p>Input validation is enforced at the web edge; the constraint annotations here document the contract
 * for non-web callers and mirror the admin request records ({@code REQUIRED} language scope — A3).
 */
public interface InfoItemUseCase {

    /** Add a new (inactive) info item of the given type; returns its generated id. */
    UUID create(Create command);

    void updateText(UpdateText command);

    void changeType(ChangeType command);

    void changeState(ChangeState command);

    /** Re-position the item within its type in the admin/storefront ordering. */
    void changeSortOrder(ChangeSortOrder command);

    /**
     * Re-sequence every item of ONE type in one transaction: the ids get positions 0..n-1 in list order. The list
     * must be a permutation of all items of that type (active and inactive) — anything else is
     * {@link ExcursionRefException.InvalidReorder}. One batch event, not one per row.
     */
    void reorder(Reorder command);

    /** @param sortOrder the position within the type, or {@code null} to append after the type's current last one */
    record Create(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> text,
            @NotNull InfoType type,
            Integer sortOrder,
            String createdBy) {
    }

    record UpdateText(
            @NotNull UUID id,
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> text) {
    }

    record ChangeType(@NotNull UUID id, @NotNull InfoType type) {
    }

    record ChangeState(@NotNull UUID id, boolean active) {
    }

    record ChangeSortOrder(@NotNull UUID id, int sortOrder) {
    }

    record Reorder(@NotNull InfoType type, @NotNull List<@NotNull UUID> ids) {
    }
}
