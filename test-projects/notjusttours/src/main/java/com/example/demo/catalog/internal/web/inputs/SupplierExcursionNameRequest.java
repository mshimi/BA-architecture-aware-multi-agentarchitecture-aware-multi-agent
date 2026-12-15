package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body for setting the supplier's own name for the excursion. */
public record SupplierExcursionNameRequest(
        @NotBlank(message = "name is required") @Size(max = 250, message = "name must not exceed 250 characters") String name) {
}
