package com.example.demo.markup.internal.domain;

import com.example.demo.supplier.ServiceType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Repository port for {@link Markup} rows. Implemented by an infrastructure adapter over Spring Data JPA. */
public interface MarkupRepository {

    Markup save(Markup markup);

    Optional<Markup> findById(UUID id);

    /**
     * The active rows at the exact scope combination (nulls match nulls) whose validity windows overlap
     * {@code [from, until)} — the create path's conflict/replace set. Nulls in the window mean unbounded.
     */
    List<Markup> findActiveOverlappingAtScope(ServiceType serviceType, UUID serviceId, UUID supplierId,
                                              Instant from, Instant until);

    /** Every currently-active row (the resolver's source set). */
    List<Markup> findAllActive();

    /** Every row ever authored (active + deactivated), newest first. */
    List<Markup> findAllNewestFirst();
}
