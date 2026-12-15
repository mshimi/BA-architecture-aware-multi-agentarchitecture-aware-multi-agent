package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Body for wholesale-replacing the transfer arrangement: the requirement plus all per-area rules. */
public record ConfigureTransferRequest(
        @NotNull(message = "requirement is required") TransferRequirement requirement,
        @Valid List<TransferAreaInput> areas) {
}
