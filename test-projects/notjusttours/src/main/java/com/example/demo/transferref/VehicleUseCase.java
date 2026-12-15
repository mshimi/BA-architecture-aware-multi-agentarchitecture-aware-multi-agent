package com.example.demo.transferref;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/**
 * The single write API for the {@code Vehicle} aggregate (one use case per aggregate): admin-curated transfer
 * reference data. Register a vehicle (make + model + {@link VehicleCategory category}), edit it — including its
 * active state — and manage its image.
 *
 * <p>Editing follows the review-point shape (one {@link #update} covering a whole PATCH in one transaction),
 * replacing the earlier {@code rename} + {@code changeState} pair whose two-call composition could half-apply
 * (F1). The create-with-image variant was dropped as unreachable dead capability — the JSON create endpoint
 * cannot carry a file; images attach via the separate image flow (F5).
 *
 * <p>Images follow the app's media flow: the handler <em>uploads</em> the supplied {@link MultipartFile} through
 * the media module and stores the resulting media id; replacing / removing asks the media module to delete the
 * old one (via an event).
 */
public interface VehicleUseCase {

    /**
     * Register a new (inactive) vehicle; returns its id. The (make, model, category) identity must be unique
     * among vehicles (case-insensitive) — a duplicate raises {@link TransferRefException.DuplicateVehicle}.
     */
    UUID create(Create command);

    /**
     * Edit a vehicle. PATCH semantics: every facet is optional and {@code null} leaves it untouched. The
     * {@code make}/{@code model} pair must come together — supplying only one is rejected rather than
     * silently dropped; the category is create-only. One call, one transaction (F1).
     */
    void update(Update command);

    /** Upload a new image and set it (deleting the previous one, if any). */
    void setImage(SetImage command);

    /** Remove the image (and ask the media module to delete it). */
    void removeImage(RemoveImage command);

    record Create(@NotBlank String make, @NotBlank String model, @NotNull VehicleCategory category) {
    }

    record Update(@NotNull UUID id, String make, String model, Boolean active) {
    }

    record SetImage(@NotNull UUID id, @NotNull MultipartFile image) {
    }

    record RemoveImage(@NotNull UUID id) {
    }
}
