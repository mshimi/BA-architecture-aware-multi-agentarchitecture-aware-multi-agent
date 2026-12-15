package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import jakarta.validation.constraints.NotNull;

/** Body for setting the excursion's overall transfer requirement. */
public record SetTransferRequirementRequest(@NotNull(message = "requirement is required") TransferRequirement requirement) {
}
