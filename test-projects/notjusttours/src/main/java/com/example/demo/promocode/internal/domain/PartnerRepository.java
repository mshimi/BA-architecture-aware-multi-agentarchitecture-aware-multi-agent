package com.example.demo.promocode.internal.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for {@link Partner} — implemented over JPA in {@code internal.infrastructure}. */
public interface PartnerRepository {

    Partner save(Partner partner);

    Optional<Partner> findById(UUID id);

    List<Partner> findByAgencyId(UUID agencyId);

    List<Partner> findByType(Partner.PartnerType type);

    /** The partners with these ids — for name lookups, instead of loading the whole table. */
    List<Partner> findByIds(java.util.Collection<UUID> ids);

    List<Partner> findAll();
}
