package com.example.demo.excursionref;

import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/**
 * The single write API for the {@code Category} aggregate (one use case per aggregate): an admin-defined,
 * translatable grouping for excursions. Register a category (translated name + sort order, optional cover
 * image), rename it, toggle its active state, and manage its cover image. The slug is derived from the
 * English name at creation and frozen from then on — a stable storefront reference key (D1).
 *
 * <p>Input validation is enforced at the web edge; the constraint annotations here document the contract
 * for non-web callers and mirror the admin request records ({@code REQUIRED} language scope — A3).
 *
 * <p>Cover images follow the app's media flow: the handler <em>uploads</em> the supplied
 * {@link MultipartFile} via the media module and stores the resulting media id; replacing/removing asks the
 * media module to delete the old one (via an event).
 */
public interface CategoryUseCase {

    /** Register a new (inactive) category; if an {@code image} is supplied it is uploaded and set as cover. */
    UUID create(Create command);

    /** Replace the category's translated name. */
    void updateName(UpdateName command);

    /** Activate or deactivate the category. */
    void changeState(ChangeState command);

    /** Re-position the category in the admin/storefront ordering. */
    void changeSortOrder(ChangeSortOrder command);

    /**
     * Re-sequence the WHOLE list in one transaction: the ids get positions 0..n-1 in list order. The list must be
     * a permutation of every category (active and inactive) — anything else is
     * {@link ExcursionRefException.InvalidReorder}. One batch event, not one per row.
     */
    void reorder(Reorder command);

    /** Upload a new cover image and set it (deleting the previous one, if any). */
    void setCoverImage(SetCoverImage command);

    /** Remove the cover image (and ask the media module to delete it). */
    void removeCoverImage(RemoveCoverImage command);

    /** @param sortOrder the position, or {@code null} to append after the current last one */
    record Create(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> name,
            Integer sortOrder,
            MultipartFile image,
            String createdBy) {
    }

    record UpdateName(
            @NotNull UUID id,
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> name) {
    }

    record ChangeState(@NotNull UUID id, boolean active) {
    }

    record ChangeSortOrder(@NotNull UUID id, int sortOrder) {
    }

    record SetCoverImage(@NotNull UUID id, @NotNull MultipartFile image) {
    }

    record RemoveCoverImage(@NotNull UUID id) {
    }

    record Reorder(@NotNull List<@NotNull UUID> ids) {
    }
}
