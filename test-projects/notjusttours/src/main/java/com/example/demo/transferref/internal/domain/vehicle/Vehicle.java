package com.example.demo.transferref.internal.domain.vehicle;

import com.example.demo.transferref.TransferRefEvent;
import com.example.demo.transferref.VehicleCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a vehicle — admin-curated transfer reference data. Identified by a UUID, it carries the
 * {@code make} (the brand, e.g. "Toyota" or "VW") and {@code model} (e.g. "Corolla" or "Golf") separately, its
 * {@link VehicleCategory category} (the body / segment kind) and an optional {@code imageId} referencing a media
 * image. It starts inactive and is made assignable via {@link #activate()}.
 *
 * <p>Every mutation registers a {@link TransferRefEvent.VehicleStateChanged}; content changes (register / rename /
 * image) additionally register a {@link TransferRefEvent.VehicleContentChanged}.
 */
@Entity
@Table(name = "transfer_vehicles")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Vehicle extends AbstractAggregateRoot<Vehicle> {

    @Id
    private UUID id;

    /** The manufacturer / brand, e.g. "Toyota" or "VW". */
    @Column(nullable = false)
    private String make;

    /** The model within the make, e.g. "Corolla" or "Golf". */
    @Column(nullable = false)
    private String model;

    /** The body / segment kind of the vehicle. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VehicleCategory category;

    /** Media id of the vehicle's image; {@code null} when none is set. */
    @Column(name = "image_id")
    private UUID imageId;

    /** Whether the vehicle is active and therefore assignable. Starts {@code false}. */
    private boolean active;

    /** Register a new (inactive) vehicle with a caller-supplied identity. */
    public static Vehicle register(UUID id, String make, String model, VehicleCategory category) {
        Vehicle vehicle = new Vehicle();
        vehicle.id = Objects.requireNonNull(id, "id");
        vehicle.make = requireText(make, "make");
        vehicle.model = requireText(model, "model");
        vehicle.category = Objects.requireNonNull(category, "category");
        vehicle.active = false;
        vehicle.contentTouched();
        return vehicle;
    }

    /** Replace the make and model. */
    public void rename(String make, String model) {
        this.make = requireText(make, "make");
        this.model = requireText(model, "model");
        contentTouched();
    }

    /**
     * Attach (or replace) the vehicle's image. Returns the <em>displaced</em> image id — the image that was set
     * before, or {@code null} — so the caller can ask the media module to delete the now-orphaned file.
     */
    public UUID assignImage(UUID imageId) {
        UUID displaced = this.imageId;
        this.imageId = Objects.requireNonNull(imageId, "imageId");
        contentTouched();
        return displaced;
    }

    /** Drop the vehicle's image. Returns the removed image id (or {@code null}) for media cleanup. */
    public UUID removeImage() {
        UUID displaced = this.imageId;
        this.imageId = null;
        contentTouched();
        return displaced;
    }

    public void activate() {
        if (!active) {
            active = true;
            touch();
        }
    }

    public void deactivate() {
        if (active) {
            active = false;
            touch();
        }
    }

    private void touch() {
        registerEvent(new TransferRefEvent.VehicleStateChanged(id));
    }

    /** A content change: the catch-all state event (via {@link #touch()}) plus the content-specific event. */
    private void contentTouched() {
        touch();
        registerEvent(new TransferRefEvent.VehicleContentChanged(id));
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }
}
