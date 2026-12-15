package com.example.demo.catalog.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.application.usecases.commercial.stopsale.AddStopSaleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.stopsale.RemoveStopSaleUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.stopsale.PeriodInput;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSale;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleInput;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleStatus;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** Smoke tests for the commercials stop-sale edit use cases: add a stop-sale, then remove it (and a missing-id remove). */
@SpringBootTest
class CommercialsStopSaleEditsIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    AddStopSaleUseCase addStopSale;

    @Autowired
    RemoveStopSaleUseCase removeStopSale;

    private UUID seed() {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Stop Sale Edits Test")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug("stop-sale-edits-test").orElseThrow().id();
    }

    private static StopSaleInput wholeDayInput() {
        return new StopSaleInput(
                List.of(new PeriodInput(LocalDate.of(2099, 1, 1), LocalDate.of(2099, 1, 31), List.of())),
                "maintenance");
    }

    @Test
    @Transactional
    void addsAndRemovesAStopSale() {
        UUID excursionId = seed();

        Result<UUID, CommercialsException> added =
                addStopSale.execute(new AddStopSaleUseCase.Command(excursionId, wholeDayInput()));
        em.flush();

        assertThat(added).isInstanceOf(Result.Success.class);
        UUID stopSaleId = ((Result.Success<UUID, CommercialsException>) added).value();

        StopSale after = em.find(StopSale.class, stopSaleId);
        assertThat(after).isNotNull();
        assertThat(after.excursionId()).isEqualTo(excursionId);
        assertThat(after.status()).isEqualTo(StopSaleStatus.ACTIVE);
        assertThat(after.reason()).isEqualTo("maintenance");
        assertThat(after.periods()).hasSize(1);

        Result<Void, CommercialsException> removed =
                removeStopSale.execute(new RemoveStopSaleUseCase.Command(excursionId, stopSaleId));
        em.flush();

        assertThat(removed).isInstanceOf(Result.Success.class);
        em.refresh(after);
        assertThat(after.status()).isEqualTo(StopSaleStatus.INACTIVE);
        assertThat(after.deactivatedAt()).isNotNull();
    }

    @Test
    @Transactional
    void removingAnUnknownStopSaleFailsWithStopSaleNotFound() {
        UUID excursionId = seed();

        Result<Void, CommercialsException> removed =
                removeStopSale.execute(new RemoveStopSaleUseCase.Command(excursionId, UUID.randomUUID()));

        assertThat(removed).isInstanceOf(Result.Failure.class);
        assertThat(((Result.Failure<Void, CommercialsException>) removed).error())
                .isInstanceOf(CommercialsException.StopSaleNotFound.class);
    }
}
