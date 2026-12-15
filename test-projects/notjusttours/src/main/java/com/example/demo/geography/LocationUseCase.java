package com.example.demo.geography;

import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * The single write API for the {@code Location} aggregate (under an area): a translated name, a
 * {@link LocationType}, and optional contact details (coordinates / address / phone).
 */
public interface LocationUseCase {

    /** Add a new (inactive) location under the given area; returns its generated id. */
    UUID create(Create command);

    void updateName(UpdateName command);

    void changeType(ChangeType command);

    void changeState(ChangeState command);

    /**
     * Replace the contact details — coordinates (all-or-nothing; both null clears the pin), address and
     * phone — with the same validation as {@link Create}. Before this, a typo'd address or a misplaced pin
     * was permanently stuck (A4).
     */
    void updateContact(UpdateContact command);

    record Create(
            @NotNull UUID areaId,
            @NotNull @RequiredLanguages @NoBlankTranslations Translated<String> name,
            @NotNull LocationType type,
            Double latitude,
            Double longitude,
            String address,
            String phone,
            String createdBy) {
    }

    record UpdateName(@NotNull UUID id, @NotNull @RequiredLanguages @NoBlankTranslations Translated<String> name) {
    }

    record ChangeType(@NotNull UUID id, @NotNull LocationType type) {
    }

    record ChangeState(@NotNull UUID id, boolean active) {
    }

    record UpdateContact(
            @NotNull UUID id,
            Double latitude,
            Double longitude,
            String address,
            String phone) {
    }
}
