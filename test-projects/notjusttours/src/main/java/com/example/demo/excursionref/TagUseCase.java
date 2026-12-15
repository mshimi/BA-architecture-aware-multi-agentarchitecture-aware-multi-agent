package com.example.demo.excursionref;

import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * The single write API for the {@code Tag} aggregate (one use case per aggregate): an admin-defined,
 * translatable keyword suppliers assign to excursions. Its slug is derived from the <strong>English</strong>
 * name at creation, unique, and <strong>frozen from then on</strong> — a stable reference key the storefront
 * may build URLs/filters on; renaming changes only the display name (D1). Input validation is enforced at
 * the web edge; the annotations here document the contract for non-web callers ({@code REQUIRED} language
 * scope — A3).
 */
public interface TagUseCase {

    /** Register a new (inactive) tag; returns its generated id. */
    UUID create(Create command);

    /** Replace the translated display name. The slug stays frozen (see the interface Javadoc). */
    void updateName(UpdateName command);

    void changeState(ChangeState command);

    record Create(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> name,
            String createdBy) {
    }

    record UpdateName(
            @NotNull UUID id,
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> name) {
    }

    record ChangeState(@NotNull UUID id, boolean active) {
    }
}
