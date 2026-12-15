package com.example.demo.promocode.internal.queries;

import java.time.Instant;
import java.util.UUID;

/** The admin read model of a travel agency, with its worker head-count resolved by the queries handler. */
public record TravelAgencyView(UUID id, String name, String contactPerson, String phone, String email,
        String note, boolean active, int workerCount, Instant createdAt, Instant deactivatedAt) {
}
