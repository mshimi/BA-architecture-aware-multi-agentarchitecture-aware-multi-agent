package com.example.demo.geography;

import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotNull;
import java.util.Set;
import java.util.UUID;

/**
 * The single write API for the {@code Site} aggregate (a dive site / island under a country): create,
 * rename (translated), change the sea, replace the activity set, move the coordinates, and toggle the
 * active state. Sites have no cover image.
 */
public interface SiteUseCase {

    /** Add a new (inactive) site under a country; returns its generated id. */
    UUID create(Create command);

    void updateName(UpdateName command);

    void setSea(SetSea command);

    void setActivities(SetActivities command);

    void setCoordinates(SetCoordinates command);

    void changeState(ChangeState command);

    record Create(
            @NotNull UUID countryId,
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> name,
            @NotNull Sea sea,
            Set<Activity> activities,
            double lat,
            double lng,
            String createdBy) {
    }

    record UpdateName(@NotNull UUID id,
                      @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> name) {
    }

    record SetSea(@NotNull UUID id, @NotNull Sea sea) {
    }

    record SetActivities(@NotNull UUID id, Set<Activity> activities) {
    }

    record SetCoordinates(@NotNull UUID id, double lat, double lng) {
    }

    record ChangeState(@NotNull UUID id, boolean active) {
    }
}
