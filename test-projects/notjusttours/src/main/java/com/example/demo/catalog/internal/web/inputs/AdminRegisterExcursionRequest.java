package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.application.usecases.excursion.register.RegisterExcursionCommand;
import com.example.demo.catalog.internal.domain.excursion.CreatorRole;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Request an admin submits to register a new excursion — the shared {@link RegisterExcursionRequest
 * registration body} plus the target {@code supplierId}, since an admin registers on behalf of any supplier
 * (a supplier's own id comes from the authenticated principal instead). The creator role is always
 * {@code ADMIN}.
 */
public class AdminRegisterExcursionRequest extends RegisterExcursionRequest {

    /** The supplier the excursion is being registered for. */
    @NotNull(message = "supplierId is required")
    public UUID supplierId;

    /**
     * Map this admin request into a {@link RegisterExcursionCommand}, owned by the body's own {@link #supplierId}
     * and audited to {@code createdBy}, with creator role {@code ADMIN}.
     */
    public RegisterExcursionCommand toCommand(String createdBy) {
        return toCommand(supplierId, createdBy, CreatorRole.ADMIN);
    }
}