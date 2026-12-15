package com.example.demo.markup.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.demo.markup.MarkupException;
import com.example.demo.markup.MarkupProvider;
import com.example.demo.markup.MarkupProvider.MarkupRequest;
import com.example.demo.markup.MarkupProvider.MarkupResult;
import com.example.demo.markup.MarkupScope;
import com.example.demo.markup.internal.domain.Markup;
import com.example.demo.markup.internal.domain.MarkupRepository;
import com.example.demo.supplier.ServiceType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Unit tests for the resolver's specificity ladder, validity windows and synthetic default (no Spring, no DB). */
class MarkupResolverTest {

    private static final UUID SERVICE = UUID.randomUUID();
    private static final UUID SUPPLIER = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();

    /** The default configuration (fallback 50%). */
    private static MarkupProperties defaults() {
        return new MarkupProperties(null);
    }

    /** A repository backed by a fixed list of active rows. */
    private static MarkupRepository repoOf(Markup... active) {
        return new MarkupRepository() {
            @Override
            public Markup save(Markup markup) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Optional<Markup> findById(UUID id) {
                return Optional.empty();
            }

            @Override
            public List<Markup> findActiveOverlappingAtScope(ServiceType serviceType, UUID serviceId,
                    UUID supplierId, Instant from, Instant until) {
                return List.of();
            }

            @Override
            public List<Markup> findAllActive() {
                return List.of(active);
            }

            @Override
            public List<Markup> findAllNewestFirst() {
                return List.of(active);
            }
        };
    }

    private static Markup row(ServiceType type, UUID serviceId, UUID supplierId, String percent) {
        return row(type, serviceId, supplierId, percent, null, null);
    }

    private static Markup row(ServiceType type, UUID serviceId, UUID supplierId, String percent,
                              Instant from, Instant until) {
        return Markup.create(type, serviceId, supplierId, new BigDecimal(percent), null, from, until, ADMIN);
    }

    private static MarkupRequest excursionRequest() {
        return new MarkupRequest(ServiceType.EXCURSIONS, SERVICE, SUPPLIER);
    }

    @Test
    void noMatchingRowYieldsTheSyntheticDefault() {
        MarkupResolver resolver = new MarkupResolver(repoOf(), defaults());

        MarkupResult result = resolver.resolve(excursionRequest());

        assertThat(result.percentage()).isEqualByComparingTo(MarkupProvider.DEFAULT_PERCENTAGE); // 50
        assertThat(result.scope()).isEqualTo(MarkupScope.DEFAULT);
        assertThat(result.markupId()).isEqualTo(MarkupProvider.DEFAULT_MARKUP_ID);
        assertThat(MarkupProvider.isDefault(result.markupId())).isTrue();
    }

    @Test
    void theConfiguredDefaultOverridesTheConstant() {
        MarkupResolver resolver = new MarkupResolver(repoOf(), new MarkupProperties(new BigDecimal("35")));

        assertThat(resolver.resolve(excursionRequest()).percentage()).isEqualByComparingTo("35");
    }

    @Test
    void globalRowAppliesWhenNothingMoreSpecificExists() {
        MarkupResolver resolver = new MarkupResolver(repoOf(row(null, null, null, "10")), defaults());

        MarkupResult result = resolver.resolve(excursionRequest());

        assertThat(result.percentage()).isEqualByComparingTo("10");
        assertThat(result.scope()).isEqualTo(MarkupScope.GLOBAL);
    }

    @Test
    void theMostSpecificMatchingRowWins() {
        Markup exact = row(ServiceType.EXCURSIONS, SERVICE, SUPPLIER, "20");
        Markup supplier = row(null, null, SUPPLIER, "15");
        Markup global = row(null, null, null, "10");
        MarkupResolver resolver = new MarkupResolver(repoOf(supplier, global, exact), defaults());

        MarkupResult result = resolver.resolve(excursionRequest());

        assertThat(result.percentage()).isEqualByComparingTo("20");
        assertThat(result.scope()).isEqualTo(MarkupScope.EXACT);
        assertThat(result.markupId()).isEqualTo(exact.id());
    }

    @Test
    void fallsBackDownTheLadderToTheSupplierScope() {
        Markup supplier = row(null, null, SUPPLIER, "15");
        Markup global = row(null, null, null, "10");
        MarkupResolver resolver = new MarkupResolver(repoOf(global, supplier), defaults());

        MarkupResult result = resolver.resolve(excursionRequest());

        assertThat(result.percentage()).isEqualByComparingTo("15");
        assertThat(result.scope()).isEqualTo(MarkupScope.SUPPLIER);
    }

    @Test
    void aMissingSupplierIdIsACallerBug() {
        MarkupResolver resolver = new MarkupResolver(repoOf(), defaults());

        assertThatExceptionOfType(MarkupException.MissingSupplierId.class).isThrownBy(() ->
                resolver.resolve(new MarkupRequest(ServiceType.EXCURSIONS, SERVICE, null)));
    }

    @Test
    void aTypelessRequestResolvesTheSupplierRungWithItsTrueScope() {
        // F3: with a null serviceType the TYPE_SUPPLIER probe key used to equal the SUPPLIER key, so a
        // supplier-scope row was reported as TYPE_SUPPLIER. The percentage was right; the label was not.
        Markup supplier = row(null, null, SUPPLIER, "15");
        MarkupResolver resolver = new MarkupResolver(repoOf(supplier), defaults());

        MarkupResult result = resolver.resolve(new MarkupRequest(null, null, SUPPLIER));

        assertThat(result.percentage()).isEqualByComparingTo("15");
        assertThat(result.scope()).isEqualTo(MarkupScope.SUPPLIER);
    }

    @Test
    void aTypelessRequestReportsAGlobalMatchAsGlobalNotType() {
        MarkupResolver resolver = new MarkupResolver(repoOf(row(null, null, null, "10")), defaults());

        MarkupResult result = resolver.resolve(new MarkupRequest(null, null, SUPPLIER));

        assertThat(result.scope()).isEqualTo(MarkupScope.GLOBAL);
    }

    // ── validity windows ─────────────────────────────────────────────────────────────────────────

    @Test
    void aRuleOutsideItsWindowFallsThroughToTheNextRung() {
        Instant now = Instant.now();
        Markup expiredSupplier = row(null, null, SUPPLIER, "25", now.minusSeconds(7200), now.minusSeconds(3600));
        Markup global = row(null, null, null, "10");
        MarkupResolver resolver = new MarkupResolver(repoOf(expiredSupplier, global), defaults());

        MarkupResult result = resolver.resolve(excursionRequest());

        assertThat(result.percentage()).isEqualByComparingTo("10");
        assertThat(result.scope()).isEqualTo(MarkupScope.GLOBAL);
    }

    @Test
    void aPreStagedRuleStaysDormantUntilItsWindowOpens() {
        Instant now = Instant.now();
        Markup future = row(null, null, SUPPLIER, "30", now.plusSeconds(3600), null);
        Markup current = row(null, null, SUPPLIER, "15", null, now.plusSeconds(3600));
        MarkupResolver resolver = new MarkupResolver(repoOf(future, current), defaults());

        MarkupResult result = resolver.resolve(excursionRequest());

        assertThat(result.percentage()).isEqualByComparingTo("15");
        assertThat(result.markupId()).isEqualTo(current.id());
    }
}
