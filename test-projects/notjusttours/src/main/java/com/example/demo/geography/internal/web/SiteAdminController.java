package com.example.demo.geography.internal.web;

import com.example.demo.geography.Activity;
import com.example.demo.geography.GeographyException;
import com.example.demo.geography.GeographyQueries;
import com.example.demo.geography.GeographySearch;
import com.example.demo.geography.Sea;
import com.example.demo.geography.SiteStats;
import com.example.demo.geography.SiteUseCase;
import com.example.demo.geography.SiteView;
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
import java.util.Set;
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
 * Admin API for managing sites ({@code /api/admin/sites}; restricted to {@code ROLE_ADMIN}). A site is a
 * dive-site / island under a country with a translated name, a {@link Sea}, a set of {@link Activity}s,
 * and coordinates — no cover image. Wraps the {@code geography} {@link SiteUseCase} and
 * {@link GeographyQueries} (flexible paginated search by country, sea, activity). Names must cover every
 * {@code required} language.
 */
@RestController
@RequestMapping("/api/admin/sites")
class SiteAdminController {

    private final SiteUseCase sites;
    private final GeographyQueries queries;

    SiteAdminController(SiteUseCase sites, GeographyQueries queries) {
        this.sites = sites;
        this.queries = queries;
    }

    @GetMapping
    Page<SiteView> list(@RequestParam(value = "q", required = false) String query,
                  @RequestParam(value = "active", required = false) Boolean active,
                  @RequestParam(value = "countryId", required = false) UUID countryId,
                  @RequestParam(value = "countrySlug", required = false) String countrySlug,
                  @RequestParam(value = "sea", required = false) Sea sea,
                  @RequestParam(value = "activity", required = false) Activity activity,
                  @RequestParam(value = "sort", required = false) GeographySearch.Site.Sort sort,
                  @RequestParam(value = "dir", defaultValue = "asc") String dir,
                  @RequestParam(value = "view", defaultValue = "summary") String view,
                  @RequestParam(value = "page", defaultValue = "0") int page,
                  @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchSites(
                new GeographySearch.Site(query, active, countryId, countrySlug, sea, activity, sort, "desc".equalsIgnoreCase(dir), page, size),
                "detail".equalsIgnoreCase(view));
    }

    /**
     * Dashboard overview: total / active / inactive sites — across the catalog, or (when {@code ?countryId=} is
     * given) scoped to that country. A literal path, matched ahead of {@code /{id}}.
     */
    @GetMapping("/stats")
    SiteStats stats(@RequestParam(value = "countryId", required = false) UUID countryId) {
        return queries.siteStats(countryId);
    }

    /** {@code ?view=summary|detail} (default detail, which nests the country summary). */
    @GetMapping("/{id}")
    SiteView get(@PathVariable UUID id, @RequestParam(value = "view", defaultValue = "detail") String view) {
        return "summary".equalsIgnoreCase(view)
                ? queries.siteSummary(id).orElseThrow(() -> new GeographyException.SiteNotFound(id))
                : queries.site(id).orElseThrow(() -> new GeographyException.SiteNotFound(id));
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request,
                                           @CurrentAdmin UserRole.AdminRole admin) {
        UUID id = sites.create(new SiteUseCase.Create(
                request.countryId(), request.name(), request.sea(), request.activities(),
                request.lat(), request.lng(), Admins.createdBy(admin)));
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    /**
     * Partial update: name? / sea? / activities? / active? / coordinates (both lat and lng together — a
     * one-sided pair is a 400, no longer a silent no-op — W2).
     */
    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        if ((request.lat() == null) != (request.lng() == null)) {
            throw new IllegalArgumentException("lat and lng must be provided together");
        }
        if (request.name() != null) {
            sites.updateName(new SiteUseCase.UpdateName(id, request.name()));
        }
        if (request.sea() != null) {
            sites.setSea(new SiteUseCase.SetSea(id, request.sea()));
        }
        if (request.activities() != null) {
            sites.setActivities(new SiteUseCase.SetActivities(id, request.activities()));
        }
        if (request.lat() != null && request.lng() != null) {
            sites.setCoordinates(new SiteUseCase.SetCoordinates(id, request.lat(), request.lng()));
        }
        if (request.active() != null) {
            sites.changeState(new SiteUseCase.ChangeState(id, request.active()));
        }
        return ResponseEntity.noContent().build();
    }

    // Boxed @NotNull coordinates (W2): primitive doubles turned an omitted pair into a "valid" site at
    // (0,0) in the Gulf of Guinea. @TranslationLength keeps the name/slug inside their columns (W1).
    record CreateRequest(
            @NotNull UUID countryId,
            @NotNull @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 120) Translated<String> name,
            @NotNull Sea sea,
            Set<Activity> activities,
            @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng) {
    }

    record UpdateRequest(
            @RequiredLanguages(scope = LanguageScope.REQUIRED) @NoBlankTranslations
            @TranslationLength(max = 120) Translated<String> name,
            Sea sea,
            Set<Activity> activities,
            @DecimalMin("-90") @DecimalMax("90") Double lat,
            @DecimalMin("-180") @DecimalMax("180") Double lng,
            Boolean active) {
    }

    record CreatedResponse(UUID id) {
    }
}
