package com.example.demo.geography.internal.application;

import com.example.demo.geography.CityUseCase;
import com.example.demo.geography.GeographyException;
import com.example.demo.geography.Polygon;
import com.example.demo.shared.domain.Slugs;
import com.example.demo.geography.internal.domain.area.Area;
import com.example.demo.geography.internal.domain.area.AreaRepository;
import com.example.demo.geography.internal.domain.city.City;
import com.example.demo.geography.internal.domain.city.CityRepository;
import com.example.demo.geography.internal.domain.country.CountryRepository;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link CityUseCase}. */
@UseCase
class CityHandler implements CityUseCase {

    private static final String ENTITY_TYPE = "city";

    private final CityRepository cities;
    private final CountryRepository countries;
    private final AreaRepository areas;
    private final CoverImages coverImages;

    CityHandler(CityRepository cities, CountryRepository countries, AreaRepository areas,
            CoverImages coverImages) {
        this.cities = cities;
        this.countries = countries;
        this.areas = areas;
        this.coverImages = coverImages;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        if (countries.findById(command.countryId()).isEmpty()) {
            throw new GeographyException.CountryNotFound(command.countryId());
        }
        String slug = Slugs.from(command.name().get(Language.ENGLISH));
        if (cities.existsBySlug(slug)) {
            throw new GeographyException.SlugAlreadyExists(slug);
        }
        requireNoCityOverlap(null, command.polygon());
        City city = City.add(command.countryId(), command.name(), slug, command.sortOrder(), command.zoneId(),
                command.polygon(), command.createdBy());
        if (CoverImages.isPresent(command.image())) {
            city.setCoverImage(coverImages.upload(ENTITY_TYPE, city.id(), command.image()));
        }
        return cities.save(city).id();
    }

    @Override
    @Transactional
    public void updateName(UpdateName command) {
        City city = require(command.id());
        city.rename(command.name());
        cities.save(city);
    }

    @Override
    @Transactional
    public void changeState(ChangeState command) {
        City city = require(command.id());
        if (command.active()) {
            city.activate();
        } else {
            city.deactivate();
        }
        cities.save(city);
    }

    @Override
    @Transactional
    public void changeZone(ChangeZone command) {
        City city = require(command.id());
        city.moveToZone(command.zoneId());
        cities.save(city);
    }

    @Override
    @Transactional
    public void updatePolygon(UpdatePolygon command) {
        City city = require(command.id());
        requireNoCityOverlap(city.id(), command.polygon());
        // A redraw must not orphan areas already drawn inside the old outline. Areas from before
        // the refactor (polygon still NULL) cannot be checked and do not block the redraw.
        List<Area> orphaned = areas.findByCityId(city.id()).stream()
                .filter(area -> area.polygon() != null && !command.polygon().contains(area.polygon()))
                .toList();
        if (!orphaned.isEmpty()) {
            throw new IllegalArgumentException("the new city polygon leaves these areas outside: "
                    + orphaned.stream().map(Area::name).collect(Collectors.joining(", "))
                    + " — redraw them first or draw the city larger");
        }
        city.redraw(command.polygon());
        cities.save(city);
    }

    @Override
    @Transactional
    public void setCoverImage(SetCoverImage command) {
        City city = require(command.id());
        UUID previous = city.coverImageId();
        city.setCoverImage(coverImages.upload(ENTITY_TYPE, city.id(), command.image()));
        cities.save(city);
        coverImages.requestDelete(previous);
    }

    @Override
    @Transactional
    public void removeCoverImage(RemoveCoverImage command) {
        City city = require(command.id());
        UUID previous = city.coverImageId();
        city.removeCoverImage();
        cities.save(city);
        coverImages.requestDelete(previous);
    }

    private City require(UUID id) {
        return cities.findById(id).orElseThrow(() -> new GeographyException.CityNotFound(id));
    }

    /**
     * City outlines may not overlap each other — anywhere, across countries too ({@code selfId}
     * excludes the city being redrawn; {@code null} on create, where no id exists yet). Undrawn
     * cities cannot clash. Neighbours should leave a sliver of space, not share a border (the
     * {@link Polygon#overlaps} boundary caveat).
     */
    private void requireNoCityOverlap(@Nullable UUID selfId, Polygon polygon) {
        List<City> clashing = cities.findAll().stream()
                .filter(other -> !other.id().equals(selfId))
                .filter(other -> other.polygon() != null && polygon.overlaps(other.polygon()))
                .toList();
        if (!clashing.isEmpty()) {
            throw new IllegalArgumentException("the city polygon overlaps: "
                    + clashing.stream().map(City::slug).collect(Collectors.joining(", "))
                    + " — city outlines may not overlap");
        }
    }
}
