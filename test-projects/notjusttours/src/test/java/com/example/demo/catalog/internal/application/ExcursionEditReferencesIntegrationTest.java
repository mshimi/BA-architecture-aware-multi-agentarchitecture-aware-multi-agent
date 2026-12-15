package com.example.demo.catalog.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.application.usecases.excursion.classification.SetCategoriesUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.transfer.AssignAreaTransferUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.excursionref.CategoryUseCase;
import com.example.demo.geography.AreaUseCase;
import com.example.demo.geography.CityUseCase;
import com.example.demo.geography.Polygon;
import com.example.demo.geography.CountryUseCase;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exercises the classification / transfer edit use cases against real data: the referenced entity must exist and
 * be active (else {@code Result.failure}), the change is visible through the read model, and a supplier may only
 * edit its own excursion (ownership â†’ {@code ExcursionNotFound}). Representative of the whole set â€” they all share
 * the load â†’ validate â†’ apply â†’ save shape.
 */
@SpringBootTest
class ExcursionEditReferencesIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    SetCategoriesUseCase setCategories;

    @Autowired
    AssignAreaTransferUseCase assignAreaTransfer;

    @Autowired
    CategoryUseCase categoryUseCase;

    @Autowired
    CountryUseCase countryUseCase;

    @Autowired
    CityUseCase cityUseCase;

    @Autowired
    AreaUseCase areaUseCase;

    private UUID seedExcursion(UUID supplierId) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Edit Test Excursion")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(supplierId), Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug("edit-test-excursion").orElseThrow().id();
    }

    private UUID activeCategory() {
        UUID id = categoryUseCase.create(new CategoryUseCase.Create(
                new Translated<>(Map.of(Language.ENGLISH, "Diving")), 0, null, "test"));
        categoryUseCase.changeState(new CategoryUseCase.ChangeState(id, true));
        return id;
    }

    private UUID activeArea() {
        UUID countryId = countryUseCase.create(new CountryUseCase.Create(
                "EG", new Translated<>(Map.of(Language.ENGLISH, "Egypt")), null, "test"));
        UUID cityId = cityUseCase.create(new CityUseCase.Create(
                countryId, new Translated<>(Map.of(Language.ENGLISH, "Hurghada")), 0, "Africa/Cairo",
                Polygon.box(27.0, 33.0, 27.5, 33.9), null, "test"));
        UUID areaId = areaUseCase.create(new AreaUseCase.Create(cityId, "Sekala", 0,
                Polygon.box(27.1, 33.1, 27.2, 33.2), "test"));
        areaUseCase.changeState(new AreaUseCase.ChangeState(areaId, true));
        return areaId;
    }

    @Test
    @Transactional
    void setCategoriesAppliesAnActiveCategory() {
        UUID supplierId = UUID.randomUUID();
        UUID id = seedExcursion(supplierId);
        UUID categoryId = activeCategory();

        Result<Void, ExcursionException> result =
                setCategories.execute(new SetCategoriesUseCase.Command(id, null, Set.of(categoryId)));
        assertThat(result.isSuccess()).isTrue();

        em.flush();
        assertThat(queries.byId(id).orElseThrow().categoryIds()).containsExactly(categoryId);
    }

    @Test
    @Transactional
    void setCategoriesRejectsAnInactiveCategory() {
        UUID id = seedExcursion(UUID.randomUUID());
        UUID inactive = categoryUseCase.create(new CategoryUseCase.Create(
                new Translated<>(Map.of(Language.ENGLISH, "Hidden")), 0, null, "test")); // not activated

        Result<Void, ExcursionException> result =
                setCategories.execute(new SetCategoriesUseCase.Command(id, null, Set.of(inactive)));
        assertThat(result).isInstanceOf(Result.Failure.class);
        assertThat(((Result.Failure<Void, ExcursionException>) result).error())
                .isInstanceOf(ExcursionException.InvalidReference.class);
    }

    @Test
    @Transactional
    void editIsScopedToTheOwningSupplier() {
        UUID owner = UUID.randomUUID();
        UUID id = seedExcursion(owner);
        UUID categoryId = activeCategory();

        // a different supplier is treated as if the excursion does not exist
        Result<Void, ExcursionException> result = setCategories.execute(
                new SetCategoriesUseCase.Command(id, UUID.randomUUID(), Set.of(categoryId)));
        assertThat(((Result.Failure<Void, ExcursionException>) result).error())
                .isInstanceOf(ExcursionException.ExcursionNotFound.class);
    }

    @Test
    @Transactional
    void assignAreaTransferAppliesAnActiveArea() {
        UUID id = seedExcursion(UUID.randomUUID());
        UUID areaId = activeArea();

        Result<Void, ExcursionException> result = assignAreaTransfer.execute(new AssignAreaTransferUseCase.Command(
                id, null, areaId, new BigDecimal("10.00"), PickupTimeWindow.of(30, 45)));
        assertThat(result.isSuccess()).isTrue();

        em.flush();
        var transfers = queries.byId(id).orElseThrow().areaTransfers();
        assertThat(transfers).hasSize(1);
        assertThat(transfers.get(0).areaId()).isEqualTo(areaId);
    }

    @Test
    @Transactional
    void assignAreaTransferRejectsAnUnknownArea() {
        UUID id = seedExcursion(UUID.randomUUID());

        Result<Void, ExcursionException> result = assignAreaTransfer.execute(new AssignAreaTransferUseCase.Command(
                id, null, UUID.randomUUID(), new BigDecimal("10.00"), PickupTimeWindow.of(30, 45)));
        assertThat(((Result.Failure<Void, ExcursionException>) result).error())
                .isInstanceOf(ExcursionException.InvalidReference.class);
    }
}
