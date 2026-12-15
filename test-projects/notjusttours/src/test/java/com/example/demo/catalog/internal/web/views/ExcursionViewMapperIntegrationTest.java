package com.example.demo.catalog.internal.web.views;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.catalog.internal.queries.inputs.ExcursionSearch;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.catalog.internal.external.ExcursionRefGateway;
import com.example.demo.excursionref.BookingFieldType;
import com.example.demo.excursionref.BookingFieldUseCase;
import com.example.demo.excursionref.CategoryUseCase;
import com.example.demo.geography.AreaUseCase;
import com.example.demo.geography.CityUseCase;
import com.example.demo.geography.Polygon;
import com.example.demo.geography.CountryUseCase;
import com.example.demo.language.Language;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.supplier.SupplierUseCase;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exercises {@link ExcursionViewMapper} end-to-end against real data (Testcontainers Postgres): a persisted
 * {@link Excursion} is projected by {@link ExcursionQueries} into an {@link ExcursionRow}, then assembled into
 * the {@link ExcursionView} shapes. Proves the admin summary/detail enrichment (supplier + excursionref names),
 * that the supplier-portal shapes omit the supplier block, that a summary omits detail-only fields, and the
 * id-only fallback when a referenced supplier / category no longer resolves.
 */
@SpringBootTest
class ExcursionViewMapperIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    ExcursionViewMapper mapper;

    @Autowired
    SupplierUseCase supplierUseCase;

    @Autowired
    CategoryUseCase categoryUseCase;

    @Autowired
    BookingFieldUseCase bookingFieldUseCase;

    @Autowired
    CountryUseCase countryUseCase;

    @Autowired
    CityUseCase cityUseCase;

    @Autowired
    AreaUseCase areaUseCase;

    private record Seed(UUID supplierId, UUID categoryId, UUID bookingFieldId) {
    }

    private Seed seedExcursion() {
        UUID supplierId = supplierUseCase.register(new SupplierUseCase.Register(
                "Red Sea Diving Co", "book@redsea.example", null, null, "EG", "We run dives.", null, "admin"));
        UUID categoryId = categoryUseCase.create(new CategoryUseCase.Create(
                new Translated<>(Map.of(Language.ENGLISH, "Diving")), 0, null, "admin"));
        UUID bookingFieldId = bookingFieldUseCase.create(new BookingFieldUseCase.Create(
                new Translated<>(Map.of(Language.ENGLISH, "Pickup point")), null, null,
                BookingFieldType.TEXT, null, com.example.demo.excursionref.PrefillSource.NONE, 0, "admin"));

        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Sunset Felucca Cruise")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(supplierId), Currency.EUR)
                .supplierExcursionName("Felucca at dusk")
                .paxRange(new PaxRange(2, 8))
                .categories(Set.of(categoryId))
                .bookingFields(List.of(new BookingFieldAssignment(
                        bookingFieldId, true, BookingFieldAssignment.Scope.PER_BOOKING, 1)))
                // deliberately not the default (ALLOWED/24), so the view is proven to carry the row's own rule
                .bookingFieldAmendment(new BookingFieldAmendment(BookingFieldAmendment.Policy.DENIED, 48))
                .build();
        em.persist(excursion);
        em.flush();
        em.clear();
        return new Seed(supplierId, categoryId, bookingFieldId);
    }

    private ExcursionRow row(UUID supplierId) {
        UUID id = queries.getPaginated(ExcursionSearch.builder().supplierId(supplierId).build(),
                PageRequest.of(0, 20)).getContent().get(0).id();
        return queries.byId(id).orElseThrow();
    }

    @Test
    @Transactional
    void adminSummaryAndDetailAreEnriched() {
        Seed seed = seedExcursion();
        var rows = queries.getPaginated(ExcursionSearch.builder().supplierId(seed.supplierId()).build(),
                PageRequest.of(0, 20));

        // â”€â”€ Summary: supplier resolved; title is the whole Translated document; detail-only fields omitted â”€â”€
        Page<ExcursionView> summaries = mapper.summariesForAdmin(rows);
        assertThat(summaries.total()).isEqualTo(1);
        ExcursionView summary = summaries.items().get(0);
        assertThat(summary.supplier().companyName()).isEqualTo("Red Sea Diving Co");
        assertThat(summary.supplier().country()).isEqualTo("EG");
        assertThat(summary.title().get(Language.ENGLISH)).isEqualTo("Sunset Felucca Cruise");
        // summary now carries these constraint/classification fields
        assertThat(summary.transferRequirement()).isEqualTo(TransferRequirement.OPTIONAL);
        assertThat(summary.costCurrency()).isEqualTo(Currency.EUR);
        assertThat(summary.minPax()).isEqualTo(2);
        assertThat(summary.maxPax()).isEqualTo(8);
        // but genuinely detail-only fields are still omitted from a summary
        assertThat(summary.cancellation()).isNull();
        assertThat(summary.categories()).isNull();
        assertThat(summary.bookingFieldAmendment()).isNull();

        // â”€â”€ Detail: supplier details + resolved category name + merged booking field + pass-through content â”€â”€
        ExcursionView detail = mapper.detailsForAdmin(row(seed.supplierId()));
        assertThat(detail.supplier().companyName()).isEqualTo("Red Sea Diving Co");
        assertThat(detail.supplier().slug()).isEqualTo("red-sea-diving-co");
        assertThat(detail.supplier().status()).isEqualTo("ACTIVE");
        assertThat(detail.transferRequirement()).isEqualTo(TransferRequirement.OPTIONAL);
        assertThat(detail.minPax()).isEqualTo(2);
        assertThat(detail.cancellation()).isNotNull(); // the builder always applies a (default) cancellation policy

        assertThat(detail.categories()).hasSize(1);
        assertThat(detail.categories().get(0).id()).isEqualTo(seed.categoryId());
        assertThat(detail.categories().get(0).name().get(Language.ENGLISH)).isEqualTo("Diving");

        assertThat(detail.bookingFields()).hasSize(1);
        ExcursionView.BookingFieldRef bookingField = detail.bookingFields().get(0);
        assertThat(bookingField.id()).isEqualTo(seed.bookingFieldId());
        assertThat(bookingField.label().get(Language.ENGLISH)).isEqualTo("Pickup point");
        assertThat(bookingField.type()).isEqualTo(ExcursionRefGateway.FieldType.TEXT);
        assertThat(bookingField.required()).isTrue();
        assertThat(bookingField.scope()).isEqualTo("PER_BOOKING");

        assertThat(detail.bookingFieldAmendment().policy()).isEqualTo(ExcursionRow.AmendmentPolicy.DENIED);
        assertThat(detail.bookingFieldAmendment().hoursBeforeStart()).isEqualTo(48);
    }

    @Test
    @Transactional
    void supplierShapesOmitTheSupplierBlock() {
        Seed seed = seedExcursion();
        ExcursionRow row = row(seed.supplierId());

        ExcursionView summary = mapper.summaryForSupplier(row);
        assertThat(summary.supplier()).isNull();
        assertThat(summary.title().get(Language.ENGLISH)).isEqualTo("Sunset Felucca Cruise");

        ExcursionView detail = mapper.detailsForSupplier(row);
        assertThat(detail.supplier()).isNull();
        assertThat(detail.categories()).hasSize(1); // content is still fully populated
        assertThat(detail.transferRequirement()).isEqualTo(TransferRequirement.OPTIONAL);
    }

    @Test
    @Transactional
    void keepsIdOnlyRefsWhenSupplierAndCategoryDoNotResolve() {
        UUID unknownSupplier = UUID.randomUUID();
        UUID unknownCategory = UUID.randomUUID();

        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Orphan Tour")),
                        ExcursionType.PRIVATE, TransferRequirement.UNAVAILABLE, SupplierInfo.of(unknownSupplier),
                        Currency.USD)
                .categories(Set.of(unknownCategory))
                .build();
        em.persist(excursion);
        em.flush();
        em.clear();

        ExcursionRow row = row(unknownSupplier);

        ExcursionView summary = mapper.summaryForAdmin(row);
        assertThat(summary.supplier().id()).isEqualTo(unknownSupplier);
        assertThat(summary.supplier().companyName()).isNull();

        ExcursionView detail = mapper.detailsForAdmin(row);
        assertThat(detail.supplier().id()).isEqualTo(unknownSupplier);
        assertThat(detail.supplier().companyName()).isNull();
        assertThat(detail.categories()).hasSize(1);
        assertThat(detail.categories().get(0).id()).isEqualTo(unknownCategory);
        assertThat(detail.categories().get(0).name()).isNull();
    }

    @Test
    @Transactional
    void resolvesCityAndTransferAreasFromGeography() {
        UUID countryId = countryUseCase.create(new CountryUseCase.Create(
                "EG", new Translated<>(Map.of(Language.ENGLISH, "Egypt")), null, "test"));
        UUID cityId = cityUseCase.create(new CityUseCase.Create(
                countryId, new Translated<>(Map.of(Language.ENGLISH, "Hurghada")), 0, "Africa/Cairo",
                Polygon.box(27.0, 33.0, 27.5, 33.9), null, "test"));
        UUID areaId = areaUseCase.create(new AreaUseCase.Create(cityId, "Sekala", 0,
                Polygon.box(27.1, 33.1, 27.2, 33.2), "test"));

        UUID supplierId = UUID.randomUUID();
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Reef Snorkeling")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(supplierId), Currency.EUR)
                .city(cityId)
                .areaTransfers(List.of(new ExcursionBuilder.AreaTransferInput(
                        areaId, new BigDecimal("10.00"), PickupTimeWindow.of(30, 45))))
                .build();
        em.persist(excursion);
        em.flush();
        em.clear();

        ExcursionRow row = row(supplierId);

        // detail resolves the owning city and the transfer's area to summaries (cityId is gone from the view)
        ExcursionView detail = mapper.detailsForAdmin(row);
        assertThat(detail.city().id()).isEqualTo(cityId);
        assertThat(detail.city().name().get(Language.ENGLISH)).isEqualTo("Hurghada");
        assertThat(detail.areaTransfers()).hasSize(1);
        assertThat(detail.areaTransfers().get(0).area().id()).isEqualTo(areaId);
        assertThat(detail.areaTransfers().get(0).area().name()).isEqualTo("Sekala");
        assertThat(detail.areaTransfers().get(0).amount()).isEqualByComparingTo("10.00");
        // the transfer area's parent city is resolved to the same City summary
        assertThat(detail.areaTransfers().get(0).area().city().id()).isEqualTo(cityId);
        assertThat(detail.areaTransfers().get(0).area().city().name().get(Language.ENGLISH)).isEqualTo("Hurghada");

        // the summary resolves the city too (batched over the page)
        var page = queries.getPaginated(
                ExcursionSearch.builder().supplierId(supplierId).build(), PageRequest.of(0, 20));
        ExcursionView summary = mapper.summariesForAdmin(page).items().get(0);
        assertThat(summary.city().id()).isEqualTo(cityId);
        assertThat(summary.city().name().get(Language.ENGLISH)).isEqualTo("Hurghada");
    }
}
