package com.example.demo.geography;

import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/**
 * The single write API for the {@code City} aggregate (under a country): create, rename (translated),
 * toggle active state, move to another time zone, and manage the cover image. Cover images follow the app's media flow — the handler
 * uploads the supplied {@link MultipartFile} and stores the resulting media id; replacing/removing deletes
 * the old image via an event.
 */
public interface CityUseCase {

    /** Add a new (inactive) city; if an {@code image} is supplied it is uploaded and set as cover. */
    UUID create(Create command);

    void updateName(UpdateName command);

    void changeState(ChangeState command);

    /**
     * Move the city to another IANA time zone.
     *
     * <p>Not a label edit: it changes when lead-time and cancellation deadlines fall for every product in this
     * city from now on. Bookings already sold keep the zone they froze at purchase.
     */
    void changeZone(ChangeZone command);

    /**
     * Draw (for a pre-refactor city without one) or redraw the city polygon. Every area of this city
     * that already has a polygon must remain inside the new outline — a redraw cannot orphan areas.
     */
    void updatePolygon(UpdatePolygon command);

    /** Upload a new cover image and set it (deleting the previous one, if any). */
    void setCoverImage(SetCoverImage command);

    /** Remove the cover image (and ask the media module to delete it). */
    void removeCoverImage(RemoveCoverImage command);

    record Create(
            @NotNull UUID countryId,
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> name,
            int sortOrder,
            /** IANA zone id the city's products run on, e.g. {@code "Africa/Cairo"}. Rejected if unknown. */
            @NotBlank String zoneId,
            /** The drawn city area — required (GEO REFACTOR: the NOT-NULL rule is Java's, see {@link Polygon}). */
            @NotNull Polygon polygon,
            MultipartFile image,
            String createdBy) {
    }

    record UpdateName(@NotNull UUID id,
                      @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> name) {
    }

    record ChangeState(@NotNull UUID id, boolean active) {
    }

    record ChangeZone(@NotNull UUID id, @NotBlank String zoneId) {
    }

    record UpdatePolygon(@NotNull UUID id, @NotNull Polygon polygon) {
    }

    record SetCoverImage(@NotNull UUID id, @NotNull MultipartFile image) {
    }

    record RemoveCoverImage(@NotNull UUID id) {
    }
}
