package com.example.demo.geography.internal.web;

import com.example.demo.geography.CountryStats;
import com.example.demo.geography.CountryUseCase;
import com.example.demo.geography.CountryView;
import com.example.demo.geography.GeographyException;
import com.example.demo.geography.GeographyQueries;
import com.example.demo.geography.GeographySearch;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.TranslationLength;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin API for managing countries ({@code /api/admin/countries}; ROLE_ADMIN). Wraps the {@code geography}
 * {@link CountryUseCase} and {@link GeographyQueries}. The list returns {@link CountryView.Summary}s;
 * {@code GET /{id}?view=summary|detail} returns the summary or the full {@link CountryView.Detail} (default
 * detail). Translated names must cover every {@code required} language; caller id from the framework Jwt.
 */
@RestController
@RequestMapping("/api/admin/countries")
class CountryAdminController {

    private final CountryUseCase countries;
    private final GeographyQueries queries;

    CountryAdminController(CountryUseCase countries, GeographyQueries queries) {
        this.countries = countries;
        this.queries = queries;
    }

    /** {@code ?view=summary|detail} (default summary) selects the shape of the page items. */
    @GetMapping
    Page<CountryView> list(@RequestParam(value = "q", required = false) String query,
                     @RequestParam(value = "active", required = false) Boolean active,
                     @RequestParam(value = "sort", required = false) GeographySearch.Country.Sort sort,
                     @RequestParam(value = "dir", defaultValue = "asc") String dir,
                     @RequestParam(value = "view", defaultValue = "summary") String view,
                     @RequestParam(value = "page", defaultValue = "0") int page,
                     @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchCountries(
                new GeographySearch.Country(query, active, sort, "desc".equalsIgnoreCase(dir), page, size),
                "detail".equalsIgnoreCase(view));
    }

    /**
     * Dashboard overview: total / active / inactive countries, and — when {@code ?countryId=} is given — that
     * country's city counts as well. A literal path, matched ahead of {@code /{id}}.
     */
    @GetMapping("/stats")
    CountryStats stats(@RequestParam(value = "countryId", required = false) UUID countryId) {
        return queries.countryStats(countryId);
    }

    @GetMapping("/{id}")
    CountryView get(@PathVariable UUID id, @RequestParam(value = "view", defaultValue = "detail") String view) {
        return "summary".equalsIgnoreCase(view)
                ? queries.countrySummary(id).orElseThrow(() -> new GeographyException.CountryNotFound(id))
                : queries.country(id).orElseThrow(() -> new GeographyException.CountryNotFound(id));
    }

    /** Register a new (inactive) country; upload the cover image separately. */
    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request,
                                           @CurrentAdmin UserRole.AdminRole admin) {
        UUID id = countries.create(new CountryUseCase.Create(request.isoCode(), request.name(), null,
                Admins.createdBy(admin)));
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    /** Partial update: rename (translated) and/or change the active state. */
    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        if (request.name() != null) {
            countries.updateName(new CountryUseCase.UpdateName(id, request.name()));
        }
        if (request.active() != null) {
            countries.changeState(new CountryUseCase.ChangeState(id, request.active()));
        }
        return ResponseEntity.noContent().build();
    }

    /** Upload (or replace) the cover image. */
    @PostMapping("/{id}/image")
    ResponseEntity<Void> uploadImage(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        countries.setCoverImage(new CountryUseCase.SetCoverImage(id, file));
        return ResponseEntity.noContent().build();
    }

    /** Remove the cover image. */
    @DeleteMapping("/{id}/image")
    ResponseEntity<Void> removeImage(@PathVariable UUID id) {
        countries.removeCoverImage(new CountryUseCase.RemoveCoverImage(id));
        return ResponseEntity.noContent().build();
    }

    // @TranslationLength keeps the serialized name inside varchar(4000) and the derived slug inside 255 (W1).
    record CreateRequest(
            @NotBlank String isoCode,
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 120) Translated<String> name) {
    }

    record UpdateRequest(
            @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 120) Translated<String> name,
            Boolean active) {
    }

    record CreatedResponse(UUID id) {
    }
}
