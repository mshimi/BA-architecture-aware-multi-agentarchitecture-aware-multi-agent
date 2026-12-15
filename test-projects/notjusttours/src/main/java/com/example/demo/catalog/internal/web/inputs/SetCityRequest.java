package com.example.demo.catalog.internal.web.inputs;

import java.util.UUID;

/** Body for setting the excursion's owning city; a {@code null} {@code cityId} clears it. */
public record SetCityRequest(UUID cityId) {
}
