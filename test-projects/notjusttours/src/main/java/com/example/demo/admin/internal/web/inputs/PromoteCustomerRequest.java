package com.example.demo.admin.internal.web.inputs;

import com.example.demo.admin.AdminPermission;
import jakarta.validation.constraints.NotNull;
import java.util.Set;
import java.util.UUID;

/** Body for promoting an existing customer: their user id, and the permissions to grant from the start. */
public record PromoteCustomerRequest(
        @NotNull(message = "customerId is required") UUID customerId,
        Set<AdminPermission> permissions) {
}
