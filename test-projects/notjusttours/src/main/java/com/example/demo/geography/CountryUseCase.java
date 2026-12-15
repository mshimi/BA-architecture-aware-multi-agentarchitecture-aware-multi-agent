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
 * The single write API for the {@code Country} aggregate (one use case per aggregate): register a country,
 * rename it (translated), toggle its active state, and manage its cover image. The {@code name}
 * constraints ({@link RequiredLanguages}, {@link NoBlankTranslations}) are enforced when commands are
 * validated at the delivery edge ({@code @Valid}).
 *
 * <p>Cover images follow the app's media flow: the handler <em>uploads</em> the supplied {@link MultipartFile}
 * via the media module and stores the resulting media id — callers never pass a raw image id. Replacing or
 * removing an image asks the media module to delete the old one (via an event).
 */
public interface CountryUseCase {

    /** Register a new (inactive) country; if an {@code image} is supplied it is uploaded and set as cover. */
    UUID create(Create command);

    /** Replace the country's translated name. */
    void updateName(UpdateName command);

    /** Activate or deactivate the country. */
    void changeState(ChangeState command);

    /** Upload a new cover image and set it (deleting the previous one, if any). */
    void setCoverImage(SetCoverImage command);

    /** Remove the cover image (and ask the media module to delete it). */
    void removeCoverImage(RemoveCoverImage command);

    record Create(
            @NotBlank String isoCode,
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> name,
            MultipartFile image,
            String createdBy) {
    }

    record UpdateName(@NotNull UUID id,
                      @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations Translated<String> name) {
    }

    record ChangeState(@NotNull UUID id, boolean active) {
    }

    record SetCoverImage(@NotNull UUID id, @NotNull MultipartFile image) {
    }

    record RemoveCoverImage(@NotNull UUID id) {
    }
}
