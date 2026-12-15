package com.example.demo.geography.internal.application;

import com.example.demo.geography.GeographyException;
import com.example.demo.geography.LocationUseCase;
import com.example.demo.shared.domain.Slugs;
import com.example.demo.geography.internal.domain.area.AreaRepository;
import com.example.demo.geography.internal.domain.location.Location;
import com.example.demo.geography.internal.domain.location.LocationRepository;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link LocationUseCase}. */
@UseCase
class LocationHandler implements LocationUseCase {

    private final LocationRepository locations;
    private final AreaRepository areas;

    LocationHandler(LocationRepository locations, AreaRepository areas) {
        this.locations = locations;
        this.areas = areas;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        if (areas.findById(command.areaId()).isEmpty()) {
            throw new GeographyException.AreaNotFound(command.areaId());
        }
        String slug = Slugs.from(command.name().get(Language.ENGLISH));
        if (locations.existsByAreaIdAndSlug(command.areaId(), slug)) {
            throw new GeographyException.SlugAlreadyExists(slug);
        }
        Location location = Location.add(command.areaId(), command.name(), command.type(), slug,
                command.latitude(), command.longitude(), command.address(), command.phone(), command.createdBy());
        return locations.save(location).id();
    }

    @Override
    @Transactional
    public void updateName(UpdateName command) {
        Location location = require(command.id());
        location.rename(command.name());
        locations.save(location);
    }

    @Override
    @Transactional
    public void changeType(ChangeType command) {
        Location location = require(command.id());
        location.changeType(command.type());
        locations.save(location);
    }

    @Override
    @Transactional
    public void changeState(ChangeState command) {
        Location location = require(command.id());
        if (command.active()) {
            location.activate();
        } else {
            location.deactivate();
        }
        locations.save(location);
    }

    @Override
    @Transactional
    public void updateContact(UpdateContact command) {
        Location location = require(command.id());
        location.updateContact(command.latitude(), command.longitude(), command.address(), command.phone());
        locations.save(location);
    }

    private Location require(UUID id) {
        return locations.findById(id).orElseThrow(() -> new GeographyException.LocationNotFound(id));
    }
}
