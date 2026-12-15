package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import jakarta.validation.constraints.NotNull;

/** Body for setting how a booking of this excursion is confirmed: instant payment or supplier-confirmed. */
public record ConfirmationModeRequest(@NotNull ConfirmationMode mode) {
}
