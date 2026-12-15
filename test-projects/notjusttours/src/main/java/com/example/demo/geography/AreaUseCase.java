package com.example.demo.geography;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * The single write API for the {@code Area} aggregate (under a city). Areas carry a plain English name
 * (no translation), matching the source domain.
 */
public interface AreaUseCase {

    /** Add a new (inactive) area under the given city; returns its generated id. */
    UUID create(Create command);

    void updateName(UpdateName command);

    void changeState(ChangeState command);

    /**
     * Draw (for a pre-refactor area without one) or redraw the area polygon. It must lie inside the
     * city's polygon — and the city must have one first ({@code CityPolygonMissing} otherwise).
     */
    void updatePolygon(UpdatePolygon command);

    record Create(@NotNull UUID cityId, @NotBlank String name, int sortOrder,
                  /** The drawn area — required (GEO REFACTOR: the NOT-NULL rule is Java's, see {@link Polygon}). */
                  @NotNull Polygon polygon,
                  String createdBy) {
    }

    record UpdateName(@NotNull UUID id, @NotBlank String name) {
    }

    record ChangeState(@NotNull UUID id, boolean active) {
    }

    record UpdatePolygon(@NotNull UUID id, @NotNull Polygon polygon) {
    }
}
