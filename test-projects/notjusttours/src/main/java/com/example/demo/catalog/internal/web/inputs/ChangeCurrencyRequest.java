package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.shared.domain.money.Currency;
import jakarta.validation.constraints.NotNull;

/** Body for changing the excursion's cost currency (a destructive cascade — see the use case). */
public record ChangeCurrencyRequest(@NotNull(message = "currency is required") Currency currency) {
}
