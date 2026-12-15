package com.example.demo.catalog.internal.infrastructure.commercials;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit test for the routing in {@link CachingExcursionCommercialsRepository}: both read entry points must go
 * through {@link CommercialsAggregateCache} (the {@code @Cacheable} bean) — {@code findBySlug} via the
 * {@link CommercialsSlugIndex} first — and never the delegate's full six-query re-assembly. Pure Mockito; that
 * the cache annotations actually engage is proved by {@code CommercialsCachingIntegrationTest} (with a real
 * Caffeine manager — the functional suite's {@code spring.cache.type=none} would hide a dead cache).
 */
class CachingExcursionCommercialsRepositoryTest {

    private final UUID excursionId = UUID.randomUUID();

    @Test
    void findBySlugResolvesTheIdThenLoadsThroughTheAggregateCache() {
        ExcursionCommercialsRepositoryAdapter delegate = mock(ExcursionCommercialsRepositoryAdapter.class);
        ExcursionRepository excursions = mock(ExcursionRepository.class);
        CommercialsAggregateCache aggregates = mock(CommercialsAggregateCache.class);
        ExcursionCommercials aggregate = mock(ExcursionCommercials.class);
        when(excursions.findIdBySlug("desert-safari")).thenReturn(Optional.of(excursionId));
        when(aggregates.byId(excursionId)).thenReturn(Optional.of(aggregate));

        var repository = new CachingExcursionCommercialsRepository(
                delegate, new CommercialsSlugIndex(excursions), aggregates);

        assertThat(repository.findBySlug("desert-safari")).contains(aggregate);
        verify(aggregates).byId(excursionId); // the @Cacheable bean — through a real bean reference
        verifyNoInteractions(delegate);       // never the six-query re-assembly
    }

    @Test
    void anUnknownSlugIsEmptyWithoutTouchingTheAggregateCache() {
        ExcursionCommercialsRepositoryAdapter delegate = mock(ExcursionCommercialsRepositoryAdapter.class);
        ExcursionRepository excursions = mock(ExcursionRepository.class);
        CommercialsAggregateCache aggregates = mock(CommercialsAggregateCache.class);
        when(excursions.findIdBySlug("gone")).thenReturn(Optional.empty());

        var repository = new CachingExcursionCommercialsRepository(
                delegate, new CommercialsSlugIndex(excursions), aggregates);

        assertThat(repository.findBySlug("gone")).isEmpty();
        verifyNoInteractions(aggregates, delegate);
    }

    @Test
    void findByIdGoesThroughTheAggregateCacheToo() {
        ExcursionCommercialsRepositoryAdapter delegate = mock(ExcursionCommercialsRepositoryAdapter.class);
        ExcursionRepository excursions = mock(ExcursionRepository.class);
        CommercialsAggregateCache aggregates = mock(CommercialsAggregateCache.class);
        ExcursionCommercials aggregate = mock(ExcursionCommercials.class);
        when(aggregates.byId(excursionId)).thenReturn(Optional.of(aggregate));

        var repository = new CachingExcursionCommercialsRepository(
                delegate, new CommercialsSlugIndex(excursions), aggregates);

        assertThat(repository.findById(excursionId)).contains(aggregate);
        verifyNoInteractions(delegate);
    }
}
