package com.example.demo.geography.internal.web;

import com.example.demo.geography.CityStats;
import com.example.demo.geography.CityUseCase;
import com.example.demo.geography.Polygon;
import com.example.demo.geography.CityView;
import com.example.demo.geography.GeographyException;
import com.example.demo.geography.GeographyQueries;
import com.example.demo.geography.GeographySearch;
import com.example.demo.shared.domain.time.BusinessTime;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.LanguageScope;
import com.example.demo.shared.domain.i18n.NoBlankTranslations;
import com.example.demo.shared.domain.i18n.RequiredLanguages;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.TranslationLength;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin API for managing cities ({@code /api/admin/cities}; restricted to {@code ROLE_ADMIN} by
 * {@code AdminApiRules}). Wraps the {@code geography} {@link CityUseCase} (create / update / activation /
 * cover image) and {@link GeographyQueries} (flexible paginated search). The list can be scoped to a
 * country by id <em>or</em> slug. Translated names must cover every {@code required} language
 * ({@link LanguageScope#REQUIRED}).
 */
@RestController
@RequestMapping("/api/admin/cities")
class CityAdminController {

    private final CityUseCase cities;
    private final GeographyQueries queries;

    CityAdminController(CityUseCase cities, GeographyQueries queries) {
        this.cities = cities;
        this.queries = queries;
    }

    /**
     * Flexible list: filter by active + text + country (id or slug), sort, paginate.
     * {@code ?view=summary|detail} (default summary) selects the shape of the page items.
     */
    @GetMapping
    Page<CityView> list(@RequestParam(value = "q", required = false) String query,
                  @RequestParam(value = "active", required = false) Boolean active,
                  @RequestParam(value = "countryId", required = false) UUID countryId,
                  @RequestParam(value = "countrySlug", required = false) String countrySlug,
                  @RequestParam(value = "sort", required = false) GeographySearch.City.Sort sort,
                  @RequestParam(value = "dir", defaultValue = "asc") String dir,
                  @RequestParam(value = "view", defaultValue = "summary") String view,
                  @RequestParam(value = "page", defaultValue = "0") int page,
                  @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchCities(
                new GeographySearch.City(query, active, countryId, countrySlug, sort, "desc".equalsIgnoreCase(dir), page, size),
                "detail".equalsIgnoreCase(view));
    }

    /**
     * Dashboard overview: total / active / inactive cities, and — when {@code ?cityId=} is given — that city's
     * area counts as well. A literal path, matched ahead of {@code /{id}}.
     */
    @GetMapping("/stats")
    CityStats stats(@RequestParam(value = "cityId", required = false) UUID cityId) {
        return queries.cityStats(cityId);
    }

    /** {@code ?view=summary|detail} (default detail, which nests the country summary). */
    @GetMapping("/{id}")
    CityView get(@PathVariable UUID id, @RequestParam(value = "view", defaultValue = "detail") String view) {
        return "summary".equalsIgnoreCase(view)
                ? queries.citySummary(id).orElseThrow(() -> new GeographyException.CityNotFound(id))
                : queries.city(id).orElseThrow(() -> new GeographyException.CityNotFound(id));
    }

    /** Add a new (inactive) city under a country; upload the cover image separately. */
    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request,
                                           @CurrentAdmin UserRole.AdminRole admin) {
        UUID id = cities.create(new CityUseCase.Create(
                request.countryId(), request.name(), request.sortOrder() == null ? 0 : request.sortOrder(),
                request.zoneId() == null ? BusinessTime.ZONE_ID : request.zoneId(),
                request.polygon(), null, Admins.createdBy(admin)));
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    /** Partial update: rename (translated), change the active state and/or move to another time zone. */
    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        if (request.name() != null) {
            cities.updateName(new CityUseCase.UpdateName(id, request.name()));
        }
        if (request.active() != null) {
            cities.changeState(new CityUseCase.ChangeState(id, request.active()));
        }
        if (request.zoneId() != null) {
            cities.changeZone(new CityUseCase.ChangeZone(id, request.zoneId()));
        }
        return ResponseEntity.noContent().build();
    }

    /**
     * Draw or redraw the city polygon; body is the polygon itself, {@code {"ring":[{"lat":..,"lng":..},…]}}.
     * PUT because it replaces the whole outline. 400 when the new outline would leave an existing
     * (drawn) area outside — redraw those areas first.
     */
    @PutMapping("/{id}/polygon")
    ResponseEntity<Void> updatePolygon(@PathVariable UUID id, @RequestBody Polygon polygon) {
        cities.updatePolygon(new CityUseCase.UpdatePolygon(id, polygon));
        return ResponseEntity.noContent().build();
    }

    /** Upload (or replace) the cover image. */
    @PostMapping("/{id}/image")
    ResponseEntity<Void> uploadImage(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        cities.setCoverImage(new CityUseCase.SetCoverImage(id, file));
        return ResponseEntity.noContent().build();
    }

    /** Remove the cover image. */
    @DeleteMapping("/{id}/image")
    ResponseEntity<Void> removeImage(@PathVariable UUID id) {
        cities.removeCoverImage(new CityUseCase.RemoveCoverImage(id));
        return ResponseEntity.noContent().build();
    }

    // @TranslationLength keeps the serialized name inside varchar(4000) and the derived slug inside 255 (W1).
    record CreateRequest(
            @NotNull UUID countryId,
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 120) Translated<String> name,
            Integer sortOrder,
            /** IANA zone id; omitted means the business's own zone, which is what every city was before this. */
            String zoneId,
            /** The drawn city area, as {@code {"ring":[{"lat":..,"lng":..},…]}} — required (GEO REFACTOR). */
            @NotNull Polygon polygon) {
    }

    record UpdateRequest(
            @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 120) Translated<String> name,
            Boolean active,
            String zoneId) {
    }

    record CreatedResponse(UUID id) {
    }
}
