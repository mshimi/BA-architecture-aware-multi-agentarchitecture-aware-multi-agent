package com.example.demo.geography.internal.web;

import com.example.demo.geography.AreaStats;
import com.example.demo.geography.AreaUseCase;
import com.example.demo.geography.Polygon;
import com.example.demo.geography.AreaView;
import com.example.demo.geography.GeographyException;
import com.example.demo.geography.GeographyQueries;
import com.example.demo.geography.GeographySearch;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.Page;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for managing areas ({@code /api/admin/areas}; restricted to {@code ROLE_ADMIN}). Wraps the
 * {@code geography} {@link AreaUseCase} (create / rename / activation) and {@link GeographyQueries}
 * (flexible paginated search, scoped to a city by id or slug). Areas carry a plain English name (no
 * translation) and no cover image, matching the aggregate.
 */
@RestController
@RequestMapping("/api/admin/areas")
class AreaAdminController {

    private final AreaUseCase areas;
    private final GeographyQueries queries;

    AreaAdminController(AreaUseCase areas, GeographyQueries queries) {
        this.areas = areas;
        this.queries = queries;
    }

    @GetMapping
    Page<AreaView> list(@RequestParam(value = "q", required = false) String query,
                  @RequestParam(value = "active", required = false) Boolean active,
                  @RequestParam(value = "cityId", required = false) UUID cityId,
                  @RequestParam(value = "citySlug", required = false) String citySlug,
                  @RequestParam(value = "sort", required = false) GeographySearch.Area.Sort sort,
                  @RequestParam(value = "dir", defaultValue = "asc") String dir,
                  @RequestParam(value = "view", defaultValue = "summary") String view,
                  @RequestParam(value = "page", defaultValue = "0") int page,
                  @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchAreas(
                new GeographySearch.Area(query, active, cityId, citySlug, sort, "desc".equalsIgnoreCase(dir), page, size),
                "detail".equalsIgnoreCase(view));
    }

    /**
     * Dashboard overview: total / active / inactive areas, and — when {@code ?areaId=} is given — that area's
     * location counts as well. A literal path, matched ahead of {@code /{id}}.
     */
    @GetMapping("/stats")
    AreaStats stats(@RequestParam(value = "areaId", required = false) UUID areaId) {
        return queries.areaStats(areaId);
    }

    /** {@code ?view=summary|detail} (default detail, which nests the city + country summaries). */
    @GetMapping("/{id}")
    AreaView get(@PathVariable UUID id, @RequestParam(value = "view", defaultValue = "detail") String view) {
        return "summary".equalsIgnoreCase(view)
                ? queries.areaSummary(id).orElseThrow(() -> new GeographyException.AreaNotFound(id))
                : queries.area(id).orElseThrow(() -> new GeographyException.AreaNotFound(id));
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request,
                                           @CurrentAdmin UserRole.AdminRole admin) {
        UUID id = areas.create(new AreaUseCase.Create(
                request.cityId(), request.name(), request.sortOrder() == null ? 0 : request.sortOrder(),
                request.polygon(), Admins.createdBy(admin)));
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        if (request.name() != null) {
            areas.updateName(new AreaUseCase.UpdateName(id, request.name()));
        }
        if (request.active() != null) {
            areas.changeState(new AreaUseCase.ChangeState(id, request.active()));
        }
        return ResponseEntity.noContent().build();
    }

    /**
     * Draw or redraw the area polygon; body is the polygon itself, {@code {"ring":[{"lat":..,"lng":..},…]}}.
     * PUT because it replaces the whole outline. 400 when it falls outside the city polygon, 409
     * ({@code CITY_POLYGON_MISSING}) when the city has no polygon to check against yet.
     */
    @PutMapping("/{id}/polygon")
    ResponseEntity<Void> updatePolygon(@PathVariable UUID id, @RequestBody Polygon polygon) {
        areas.updatePolygon(new AreaUseCase.UpdatePolygon(id, polygon));
        return ResponseEntity.noContent().build();
    }

    // @Size keeps the derived slug inside varchar(255) (W1).
    record CreateRequest(@NotNull UUID cityId, @NotBlank @Size(max = 120) String name, Integer sortOrder,
                         /** The drawn area, as {@code {"ring":[{"lat":..,"lng":..},…]}} — required (GEO REFACTOR). */
                         @NotNull Polygon polygon) {
    }

    record UpdateRequest(@Size(max = 120) String name, Boolean active) {
    }

    record CreatedResponse(UUID id) {
    }
}
