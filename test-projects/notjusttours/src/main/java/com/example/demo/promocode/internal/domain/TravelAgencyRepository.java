package com.example.demo.promocode.internal.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for {@link TravelAgency} — implemented over JPA in {@code internal.infrastructure}. */
public interface TravelAgencyRepository {

    TravelAgency save(TravelAgency agency);

    Optional<TravelAgency> findById(UUID id);

    List<TravelAgency> findAll();
}
