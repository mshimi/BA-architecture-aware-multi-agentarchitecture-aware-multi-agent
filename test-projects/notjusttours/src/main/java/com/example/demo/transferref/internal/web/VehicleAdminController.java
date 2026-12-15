package com.example.demo.transferref.internal.web;

import com.example.demo.shared.Page;
import com.example.demo.transferref.TransferRefException;
import com.example.demo.transferref.TransferRefQueries;
import com.example.demo.transferref.TransferRefSearch;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transferref.VehicleUseCase;
import com.example.demo.transferref.VehicleView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin API for transfer vehicles ({@code /api/admin/vehicles}; ROLE_ADMIN). Full management: register (make +
 * model + {@link VehicleCategory}), rename, activate / deactivate, and manage the image. The list + get return the
 * full {@link VehicleView.Admin} (with the active flag), searchable by make / model and paginated.
 */
@RestController
@RequestMapping("/api/admin/vehicles")
class VehicleAdminController {

    private final VehicleUseCase vehicles;
    private final TransferRefQueries queries;

    VehicleAdminController(VehicleUseCase vehicles, TransferRefQueries queries) {
        this.vehicles = vehicles;
        this.queries = queries;
    }

    /** Search by {@code q} (make / model), filter by {@code active} / {@code category}, sort + paginate. */
    @GetMapping
    Page<VehicleView.Admin> list(@RequestParam(value = "q", required = false) String query,
                                 @RequestParam(value = "active", required = false) Boolean active,
                                 @RequestParam(value = "category", required = false) VehicleCategory category,
                                 @RequestParam(value = "sort", required = false) TransferRefSearch.Vehicle.Sort sort,
                                 @RequestParam(value = "dir", defaultValue = "asc") String dir,
                                 @RequestParam(value = "page", defaultValue = "0") int page,
                                 @RequestParam(value = "size", defaultValue = "20") int size) {
        return queries.searchVehicles(new TransferRefSearch.Vehicle(
                query, active, category, sort, "desc".equalsIgnoreCase(dir), page, size));
    }

    @GetMapping("/{id}")
    VehicleView.Admin get(@PathVariable UUID id) {
        return queries.vehicle(id).orElseThrow(() -> new TransferRefException.VehicleNotFound(id));
    }

    @PostMapping
    ResponseEntity<CreatedResponse> create(@Valid @RequestBody CreateRequest request) {
        UUID id = vehicles.create(new VehicleUseCase.Create(request.make(), request.model(), request.category()));
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedResponse(id));
    }

    /**
     * Partial update — one use-case call, one transaction (F1). A half-supplied make/model pair is a 400
     * (rejected by the handler), no longer a silent no-op.
     */
    @PatchMapping("/{id}")
    ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        vehicles.update(new VehicleUseCase.Update(id, request.make(), request.model(), request.active()));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/image")
    ResponseEntity<Void> uploadImage(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        vehicles.setImage(new VehicleUseCase.SetImage(id, file));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/image")
    ResponseEntity<Void> removeImage(@PathVariable UUID id) {
        vehicles.removeImage(new VehicleUseCase.RemoveImage(id));
        return ResponseEntity.noContent().build();
    }

    record CreateRequest(@NotBlank String make, @NotBlank String model, @NotNull VehicleCategory category) {
    }

    record UpdateRequest(String make, String model, Boolean active) {
    }

    record CreatedResponse(UUID id) {
    }

}
