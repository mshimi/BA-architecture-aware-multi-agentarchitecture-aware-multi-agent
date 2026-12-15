package com.example.demo.catalog.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.inputs.ExcursionSearch;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/**
 * Executes the {@link ExcursionQueries} read path (backed by the jOOQ {@link ExcursionViewJooqRepository})
 * against a real PostgreSQL (Testcontainers): a saved aggregate is reloaded straight into an {@link ExcursionRow}
 * — proving the JSON(B)-mapped attributes (content, media, transfer areas, children policies, …) round-trip
 * through SQL + Jackson into the view's transforming constructor, and that {@code byId} / {@code bySlug} /
 * {@code getPaginated} all resolve the same row.
 */
@SpringBootTest
class ExcursionQueriesIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Test
    @Transactional
    void readPathProjectsTheAggregateIntoTheRow() {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Sunset Felucca Cruise")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .shortDescription(new Translated<>(Map.of(Language.ENGLISH, "A calm evening sail.")))
                .paxRange(new PaxRange(2, 8))
                .categories(Set.of(UUID.randomUUID()))
                .childrenPolicies(List.of(ChildrenPolicy.create("Kids", ChildrenPolicyUsage.EXCURSION,
                        List.of(new ChildAgeBand("child", 2, 11, 50, 0)))))
                .areaTransfers(List.of(new ExcursionBuilder.AreaTransferInput(
                        UUID.randomUUID(), new BigDecimal("10.00"), PickupTimeWindow.of(30, 45))))
                .build();

        em.persist(excursion);
        em.flush();
        em.clear(); // reload from Postgres (exercises the JSON reads through the projection)

        String slug = em.createQuery("select e.slug.value from Excursion e", String.class).getSingleResult();

        Optional<ExcursionRow> found = queries.bySlug(slug);
        assertThat(found).isPresent();
        ExcursionRow view = found.get();

        assertThat(view.slug()).isEqualTo(slug);
        assertThat(view.title().get(Language.ENGLISH)).isEqualTo("Sunset Felucca Cruise");
        assertThat(view.shortDescription().get(Language.ENGLISH)).isEqualTo("A calm evening sail.");
        assertThat(view.status()).isEqualTo(ExcursionStatus.DRAFT);
        assertThat(view.type()).isEqualTo(ExcursionType.SHARED);
        assertThat(view.transferRequirement()).isEqualTo(TransferRequirement.OPTIONAL);
        assertThat(view.minPax()).isEqualTo(2);
        assertThat(view.maxPax()).isEqualTo(8);
        assertThat(view.categoryIds()).hasSize(1);
        assertThat(view.childrenPolicies()).hasSize(1);
        assertThat(view.childrenPolicies().get(0).bands()).hasSize(1);
        assertThat(view.areaTransfers()).hasSize(1);
        assertThat(view.areaTransfers().get(0).amount()).isEqualByComparingTo("10.00");
        assertThat(view.areaTransfers().get(0).earliestMinutes()).isEqualTo(30);
        assertThat(view.cancellation()).isNotNull(); // the builder always applies a (default) cancellation policy

        // byId round-trips to the same excursion.
        assertThat(queries.byId(view.id())).get().extracting(ExcursionRow::slug).isEqualTo(slug);

        // getPaginated: a matching filter finds it (paged + sorted by a persisted column).
        var match = queries.getPaginated(
                ExcursionSearch.builder().type(ExcursionType.SHARED).status(ExcursionStatus.DRAFT).build(),
                PageRequest.of(0, 20, Sort.by("createdAt").descending()));
        assertThat(match.getTotalElements()).isEqualTo(1);
        assertThat(match.getContent().get(0).slug()).isEqualTo(slug);

        // getPaginated: a non-matching filter (different supplier) returns an empty page.
        var none = queries.getPaginated(
                ExcursionSearch.builder().supplierId(UUID.randomUUID()).build(),
                PageRequest.of(0, 20));
        assertThat(none.getTotalElements()).isZero();
    }

    @Test
    @Transactional
    void titleAndSupplierNameAreIndependentFilters() {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Sunset Felucca Cruise")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .supplierExcursionName("Felucca at dusk")
                .build();
        em.persist(excursion);
        em.flush();
        em.clear();

        var page = PageRequest.of(0, 20);
        // the title filter matches the title only — not the supplier-given name
        assertThat(queries.getPaginated(ExcursionSearch.builder().title("Sunset").build(), page)
                .getTotalElements()).isEqualTo(1);
        assertThat(queries.getPaginated(ExcursionSearch.builder().supplierName("Sunset").build(), page)
                .getTotalElements()).isZero();
        // the supplierName filter (the supplier-portal case) matches the supplier-given name only — not the title
        assertThat(queries.getPaginated(ExcursionSearch.builder().supplierName("dusk").build(), page)
                .getTotalElements()).isEqualTo(1);
        assertThat(queries.getPaginated(ExcursionSearch.builder().title("dusk").build(), page)
                .getTotalElements()).isZero();
    }
}