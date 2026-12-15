package com.example.demo.geography.internal.application;

import com.example.demo.geography.AreaUseCase;
import com.example.demo.geography.GeographyException;
import com.example.demo.geography.Polygon;
import com.example.demo.shared.domain.Slugs;
import com.example.demo.geography.internal.domain.area.Area;
import com.example.demo.geography.internal.domain.area.AreaRepository;
import com.example.demo.geography.internal.domain.city.City;
import com.example.demo.geography.internal.domain.city.CityRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link AreaUseCase}. */
@UseCase
class AreaHandler implements AreaUseCase {

    private final AreaRepository areas;
    private final CityRepository cities;

    AreaHandler(AreaRepository areas, CityRepository cities) {
        this.areas = areas;
        this.cities = cities;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        City city = cities.findById(command.cityId())
                .orElseThrow(() -> new GeographyException.CityNotFound(command.cityId()));
        String slug = Slugs.from(command.name());
        if (areas.existsByCityIdAndSlug(command.cityId(), slug)) {
            throw new GeographyException.SlugAlreadyExists(slug);
        }
        requireInsideCity(city, command.polygon(), command.name());
        requireNoSiblingOverlap(command.cityId(), null, command.polygon());
        Area area = Area.add(command.cityId(), command.name(), slug, command.sortOrder(),
                command.polygon(), command.createdBy());
        return areas.save(area).id();
    }

    @Override
    @Transactional
    public void updateName(UpdateName command) {
        Area area = require(command.id());
        area.rename(command.name());
        areas.save(area);
    }

    @Override
    @Transactional
    public void changeState(ChangeState command) {
        Area area = require(command.id());
        if (command.active()) {
            area.activate();
        } else {
            area.deactivate();
        }
        areas.save(area);
    }

    @Override
    @Transactional
    public void updatePolygon(UpdatePolygon command) {
        Area area = require(command.id());
        City city = cities.findById(area.cityId())
                .orElseThrow(() -> new GeographyException.CityNotFound(area.cityId()));
        requireInsideCity(city, command.polygon(), area.name());
        requireNoSiblingOverlap(area.cityId(), area.id(), command.polygon());
        area.redraw(command.polygon());
        areas.save(area);
    }

    private Area require(UUID id) {
        return areas.findById(id).orElseThrow(() -> new GeographyException.AreaNotFound(id));
    }

    /**
     * The two polygon rules, in order: the city must HAVE a polygon (pre-refactor rows without one
     * accept no areas until drawn — 409), and the area must lie INSIDE it (every vertex, ray-cast — 400).
     */
    private static void requireInsideCity(City city, Polygon areaPolygon, String areaName) {
        Polygon cityPolygon = city.polygon();
        if (cityPolygon == null) {
            throw new GeographyException.CityPolygonMissing(city.id());
        }
        if (!cityPolygon.contains(areaPolygon)) {
            throw new IllegalArgumentException(
                    "area '" + areaName + "' lies outside the city polygon — draw it inside");
        }
    }

    /**
     * Sibling areas of one city may not overlap each other ({@code selfId} excludes the area being
     * redrawn; {@code null} on create). Undrawn siblings cannot clash. Neighbours should leave a
     * sliver of space, not share a border (the {@link Polygon#overlaps} boundary caveat).
     */
    private void requireNoSiblingOverlap(UUID cityId, @Nullable UUID selfId, Polygon polygon) {
        List<Area> clashing = areas.findByCityId(cityId).stream()
                .filter(other -> !other.id().equals(selfId))
                .filter(other -> other.polygon() != null && polygon.overlaps(other.polygon()))
                .toList();
        if (!clashing.isEmpty()) {
            throw new IllegalArgumentException("the area polygon overlaps: "
                    + clashing.stream().map(Area::name).collect(Collectors.joining(", "))
                    + " — areas of one city may not overlap");
        }
    }
}
