package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.application.usecases.excursion.register.RegisterExcursionCommand;
import com.example.demo.catalog.internal.domain.excursion.CreatorRole;
import java.util.UUID;

/**
 * Request a supplier submits to register a new excursion. Carries the shared
 * {@link RegisterExcursionRequest registration body}; the owning supplier is <em>not</em> in the body — it is
 * the authenticated principal, passed to {@link #toCommand(UUID, String)} by the controller, and the creator
 * role is always {@code SUPPLIER}.
 */
public class SupplierRegisterExcursionRequest extends RegisterExcursionRequest {

    /**
     * Map this (already validated) request into a {@link RegisterExcursionCommand} owned by {@code supplierId}
     * (the authenticated supplier) and audited to {@code createdBy}, with creator role {@code SUPPLIER}.
     */
    public RegisterExcursionCommand toCommand(UUID supplierId, String createdBy) {
        return toCommand(supplierId, createdBy, CreatorRole.SUPPLIER);
    }
}