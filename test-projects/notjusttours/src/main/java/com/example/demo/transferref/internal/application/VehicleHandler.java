package com.example.demo.transferref.internal.application;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.transferref.TransferRefException;
import com.example.demo.transferref.VehicleUseCase;
import com.example.demo.transferref.internal.domain.vehicle.Vehicle;
import com.example.demo.transferref.internal.domain.vehicle.VehicleRepository;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link VehicleUseCase}. */
@UseCase
class VehicleHandler implements VehicleUseCase {

    private static final String ENTITY_TYPE = "transfer_vehicle";

    private final VehicleRepository vehicles;
    private final VehicleImages images;

    VehicleHandler(VehicleRepository vehicles, VehicleImages images) {
        this.vehicles = vehicles;
        this.images = images;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        if (vehicles.existsDuplicate(command.make(), command.model(), command.category())) {
            throw new TransferRefException.DuplicateVehicle(command.make(), command.model());
        }
        // Mint the id here (the aggregate exposes no accessor): it is the return value.
        UUID id = UUID.randomUUID();
        vehicles.save(Vehicle.register(id, command.make(), command.model(), command.category()));
        return id;
    }

    @Override
    @Transactional
    public void update(Update command) {
        if ((command.make() == null) != (command.model() == null)) {
            // A half-supplied rename used to be silently dropped (F1) — reject it instead.
            throw new IllegalArgumentException("make and model must be provided together");
        }
        Vehicle vehicle = require(command.id());
        if (command.make() != null) {
            if (vehicles.existsDuplicateOfOther(command.id(), command.make(), command.model())) {
                throw new TransferRefException.DuplicateVehicle(command.make(), command.model());
            }
            vehicle.rename(command.make(), command.model());
        }
        if (command.active() != null) {
            if (command.active()) {
                vehicle.activate();
            } else {
                vehicle.deactivate();
            }
        }
        vehicles.save(vehicle);
    }

    @Override
    @Transactional
    public void setImage(SetImage command) {
        Vehicle vehicle = require(command.id());
        UUID displaced = vehicle.assignImage(images.upload(ENTITY_TYPE, command.id(), command.image()));
        vehicles.save(vehicle);
        images.requestDelete(displaced);
    }

    @Override
    @Transactional
    public void removeImage(RemoveImage command) {
        Vehicle vehicle = require(command.id());
        UUID displaced = vehicle.removeImage();
        vehicles.save(vehicle);
        images.requestDelete(displaced);
    }

    private Vehicle require(UUID id) {
        return vehicles.findById(id).orElseThrow(() -> new TransferRefException.VehicleNotFound(id));
    }
}
