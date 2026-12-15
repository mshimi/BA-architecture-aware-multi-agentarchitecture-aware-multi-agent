package com.example.demo.markup.internal.infrastructure;

import com.example.demo.markup.internal.domain.Markup;
import com.example.demo.markup.internal.domain.MarkupRepository;
import com.example.demo.supplier.ServiceType;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Adapts the {@link MarkupJpaRepository} to the domain {@link MarkupRepository} port. The exact-scope lookup
 * matches nulls to nulls in memory over the (small) active set rather than relying on SQL {@code IS NULL}
 * gymnastics.
 */
@Repository
class MarkupRepositoryAdapter implements MarkupRepository {

    private final MarkupJpaRepository jpa;

    MarkupRepositoryAdapter(MarkupJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Markup save(Markup markup) {
        return jpa.save(markup);
    }

    @Override
    public Optional<Markup> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public List<Markup> findActiveOverlappingAtScope(ServiceType serviceType, UUID serviceId, UUID supplierId,
                                                     Instant from, Instant until) {
        return jpa.findByActiveTrue().stream()
                .filter(m -> m.serviceType() == serviceType
                        && Objects.equals(m.serviceId(), serviceId)
                        && Objects.equals(m.supplierId(), supplierId))
                .filter(m -> m.overlapsWindow(from, until))
                .toList();
    }

    @Override
    public List<Markup> findAllActive() {
        return jpa.findByActiveTrue();
    }

    @Override
    public List<Markup> findAllNewestFirst() {
        return jpa.findAllByOrderByCreatedAtDesc();
    }
}
