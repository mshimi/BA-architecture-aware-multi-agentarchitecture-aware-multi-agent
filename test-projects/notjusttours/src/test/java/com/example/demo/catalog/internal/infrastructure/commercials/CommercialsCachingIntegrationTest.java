package com.example.demo.catalog.internal.infrastructure.commercials;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * Proves the commercials caching actually engages with a real Caffeine manager (the rest of the integration
 * suite runs with {@code spring.cache.type=none}, which hides a dead cache): the second slug-addressed load of
 * the same excursion must be served from the slug index + aggregates cache without the delegate re-assembling.
 * This is the hot path of the public quote endpoint — a silent cache miss here is a performance regression the
 * functional tests cannot see.
 */
@SpringBootTest(properties = "spring.cache.type=caffeine")
class CommercialsCachingIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionCommercialsRepository repository;

    @MockitoSpyBean
    ExcursionCommercialsRepositoryAdapter delegate;

    @Autowired
    org.springframework.cache.CacheManager cacheManager;

    @Test
    @Transactional
    void aRepeatedSlugLoadIsServedEntirelyFromTheCaches() {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Cache Probe Trip")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL,
                        SupplierInfo.of(UUID.randomUUID()), Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();

        assertThat(repository.findBySlug("cache-probe-trip")).isPresent();
        assertThat(repository.findBySlug("cache-probe-trip")).isPresent();

        // Both caches are populated — the entries the eviction listener drops on a write.
        assertThat(cacheManager.getCache(CommercialsCaches.SLUG_IDS).get("cache-probe-trip")).isNotNull();
        assertThat(cacheManager.getCache(CommercialsCaches.AGGREGATES).get(excursion.id())).isNotNull();

        // First call assembles once (through the cached findById); the repeat is pure cache — no delegate work.
        verify(delegate, times(1)).findById(excursion.id());
        verify(delegate, never()).findBySlug(any());
    }
}
