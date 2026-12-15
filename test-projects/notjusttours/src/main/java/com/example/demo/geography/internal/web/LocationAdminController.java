package com.example.demo.geography.internal.web;

import com.example.demo.geography.GeographyException;
import com.example.demo.geography.GeographyQueries;
import com.example.demo.geography.GeographySearch;
import com.example.demo.geography.LocationStats;
import com.example.demo.geography.LocationType;
import com.example.demo.geography.LocationUseCase;
import com.example.demo.geography.LocationView;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.TranslationLength;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for managing locations ({@code /api/admin/locations}; restricted to {@code ROLE_ADMIN}).
 * Wraps the {@code geography} {@link LocationUseCase} (create / rename / change type / activation) and
 * {@link GeographyQueries} (flexible paginated search, scoped to an area by id or slug, and by
 * {@link LocationType}). Translated names must cover every {@code required} language. Locations have no
 * cover image, matching the aggregate.
 */
@RestController
@RequestMapping("/api/admin/locations")
class LocationAdminController {

    private final LocationUseCase locations;
    private final GeographyQueries queries;

    LocationAdminController(LocationUseCase locations, GeographyQueries queries) {
        this.locations = locations;
        this.queries = queries;
    }

    @GetMapping
    Page<LocationView> list(@RequestParam(value = "q", required = false) String query,
                      @RequestParam(value = "active", required = false) Boolean active,
                      @RequestParam(value = "areaId", required = false) UUID areaId,
                      @RequestParam(value = "areaSlug", required = false) String areaSlug,
                      @RequestParam(value = "type", required = false) LocationType type,
                      @RequestParam(value = "sort", required = false) GeographySearch.Location.Sort sort,
                      @RequestParam(value = "dir", defaultValue = "asc") String dir,
                      @RequestParam(value = "view", defaultValue = "summary") String view,
                      @RequestParam(value = "page", defaultValue = "0") int page,
                      @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchLocations(
                new GeographySearch.Location(query, active, areaId, areaSlug, type, sort, "desc".equalsIgnoreCase(dir), page, size),
                "detail".equalsIgnoreCase(view));
    }

    /**
     * Dashboard overview: total / active / inactive locations — across the catalog, or (when {@code ?areaId=} is
     * given) scoped to that area. A literal path, matched ahead of {@code /{id}}.
     */
    @GetMapping("/stats")
    LocationStats stats(@RequestParam(value = "areaId", required = false) UUID areaId) {
        return queries.locationStats(areaId);
    }

    /** {@code ?view=summary|detail} (default detail, which nests the area + city + country summaries). */
    @GetMapping("/{id}")
    LocationView get(@PathVariable UUID id, @RequestParam(value = "view", defaultValue = "detail") String view) {
        return "summary".equalsIgnoreCase(view)
                ? queries.locationSummary(id).orElseThrow(() -> new GeographyException.LocationNotFound(id))
                : queries.location(id).orElseThrow(() -> new GeographyException.LocationNotFound(id));
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request,
                                           @CurrentAdmin UserRole.AdminRole admin) {
        UUID id = locations.create(new LocationUseCase.Create(
                request.areaId(), request.name(), request.type(),
                request.latitude(), request.longitude(), request.address(), request.phone(),
                Admins.createdBy(admin)));
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    /**
     * Partial update: rename (translated), change type, change the active state, and/or replace the contact
     * block. {@code contact} is a wholesale replacement (A4): when present, its coordinates (all-or-nothing;
     * both null clears the pin), address and phone replace the stored values — omit the whole object to
     * leave contact details untouched.
     */
    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        if (request.name() != null) {
            locations.updateName(new LocationUseCase.UpdateName(id, request.name()));
        }
        if (request.type() != null) {
            locations.changeType(new LocationUseCase.ChangeType(id, request.type()));
        }
        if (request.contact() != null) {
            locations.updateContact(new LocationUseCase.UpdateContact(id,
                    request.contact().latitude(), request.contact().longitude(),
                    request.contact().address(), request.contact().phone()));
        }
        if (request.active() != null) {
            locations.changeState(new LocationUseCase.ChangeState(id, request.active()));
        }
        return ResponseEntity.noContent().build();
    }

    // @TranslationLength keeps the serialized name inside varchar(4000) and the derived slug inside 255 (W1);
    // the address column is varchar(512).
    record CreateRequest(
            @NotNull UUID areaId,
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 120) Translated<String> name,
            @NotNull LocationType type,
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude,
            @Size(max = 512) String address,
            @Size(max = 50) String phone) {
    }

    record UpdateRequest(
            @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 120) Translated<String> name,
            LocationType type,
            @Valid ContactRequest contact,
            Boolean active) {
    }

    /** The replaceable contact block (A4) — same bounds as {@link CreateRequest}. */
    record ContactRequest(
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude,
            @Size(max = 512) String address,
            @Size(max = 50) String phone) {
    }

    record CreatedResponse(UUID id) {
    }
}
