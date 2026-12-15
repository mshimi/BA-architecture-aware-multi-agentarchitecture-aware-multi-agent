package com.example.demo.excursionref;

import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/**
 * The single write API for the {@code BookingField} aggregate (one use case per aggregate): an admin-defined
 * reusable customer-data field suppliers attach to excursions (rendered on the checkout form). It carries a
 * {@link BookingFieldType}, optional select options, and translatable label / placeholder / help text. Its
 * {@code code} is derived from the English label and unique.
 *
 * <p>Improvement over the source: assignment-level concerns (per-excursion required flag, scope, audience)
 * are deferred to the future excursion↔field join; this aggregate is the reusable field <em>definition</em>.
 * Content edits and the type/options configuration are split into two focused commands.
 *
 * <p>Input validation is enforced at the web edge; the constraint annotations here document the contract
 * for non-web callers and mirror the admin request records ({@code REQUIRED} language scope — A3).
 */
public interface BookingFieldUseCase {

    /** Register a new (inactive) booking field; returns its generated id. */
    UUID create(Create command);

    /** Replace the translatable label / placeholder / help text. */
    void updateContent(UpdateContent command);

    /** Change the data type and (for SELECT) its options. */
    void configure(Configure command);

    void changeState(ChangeState command);

    /** Re-position the field in the admin/checkout ordering. */
    void changeSortOrder(ChangeSortOrder command);

    record Create(
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> label,
            Translated<String> placeholder,
            Translated<String> helpText,
            @NotNull BookingFieldType type,
            List<String> selectOptions,
            PrefillSource prefillSource,
            int sortOrder,
            String createdBy) {
    }

    record UpdateContent(
            @NotNull UUID id,
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> label,
            Translated<String> placeholder,
            Translated<String> helpText,
            PrefillSource prefillSource) {
    }

    record Configure(@NotNull UUID id, @NotNull BookingFieldType type, List<String> selectOptions) {
    }

    record ChangeState(@NotNull UUID id, boolean active) {
    }

    record ChangeSortOrder(@NotNull UUID id, int sortOrder) {
    }
}
