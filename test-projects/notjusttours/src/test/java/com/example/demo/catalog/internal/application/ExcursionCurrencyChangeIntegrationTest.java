package com.example.demo.catalog.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.application.usecases.commercial.offer.LaunchOfferUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.offer.WithdrawAllOffersUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.ChangeCurrencyUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.offer.Offer;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferInput;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferEdit;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * The currency change is a wipe, never a re-denomination: the aggregate clears its transfer area rules
 * synchronously (the requirement survives), and the offer/price-rule side of the cascade — driven by the
 * {@code ExcursionCurrencyChanged} event in production — flips every live row exactly once (idempotent bulk
 * use cases). The async listener itself is a thin composition of the two use cases exercised here.
 */
@SpringBootTest
class ExcursionCurrencyChangeIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    ChangeCurrencyUseCase changeCurrency;

    @Autowired
    LaunchOfferUseCase launchOffer;

    @Autowired
    WithdrawAllOffersUseCase withdrawAllOffers;

    private UUID seed(String title) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, title)),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug(title.toLowerCase().replace(' ', '-')).orElseThrow().id();
    }

    @Test
    @Transactional
    void changesCurrencyAndClearsTheAreaRulesButKeepsTheRequirement() {
        UUID id = seed("Currency Change Test");
        Excursion excursion = em.find(Excursion.class, id);
        excursion.updateTransfer(new TransferEdit.AssignArea(
                UUID.randomUUID(), new BigDecimal("10.00"), PickupTimeWindow.of(30, 45)));
        em.flush();
        assertThat(queries.byId(id).orElseThrow().areaTransfers()).hasSize(1);

        assertThat(changeCurrency.execute(new ChangeCurrencyUseCase.Command(id, null, Currency.USD)).isSuccess())
                .isTrue();
        em.flush();

        var row = queries.byId(id).orElseThrow();
        assertThat(row.costCurrency()).isEqualTo(Currency.USD);
        // The 10.00 was EUR; a "10.00 USD" rule would be silent re-denomination — it must be gone.
        assertThat(row.areaTransfers()).isEmpty();
        assertThat(row.transferRequirement()).isEqualTo(TransferRequirement.OPTIONAL);
    }

    @Test
    @Transactional
    void sameCurrencyIsANoOpThatKeepsTheAreaRules() {
        UUID id = seed("Currency Noop Test");
        Excursion excursion = em.find(Excursion.class, id);
        excursion.updateTransfer(new TransferEdit.AssignArea(
                UUID.randomUUID(), new BigDecimal("10.00"), PickupTimeWindow.of(30, 45)));
        em.flush();

        assertThat(changeCurrency.execute(new ChangeCurrencyUseCase.Command(id, null, Currency.EUR)).isSuccess())
                .isTrue();
        em.flush();

        var row = queries.byId(id).orElseThrow();
        assertThat(row.costCurrency()).isEqualTo(Currency.EUR);
        assertThat(row.areaTransfers()).hasSize(1);
    }

    @Test
    @Transactional
    void withdrawAllOffersFlipsEveryLiveOfferOnceAndIsIdempotent() {
        UUID id = seed("Currency Offer Wipe Test");
        UUID first = launch(id);
        UUID second = launch(id);

        Result<Integer, CommercialsException> wiped =
                withdrawAllOffers.execute(new WithdrawAllOffersUseCase.Command(id));
        em.flush();
        assertThat(((Result.Success<Integer, CommercialsException>) wiped).value()).isEqualTo(2);
        assertThat(em.find(Offer.class, first).isDisabled()).isTrue();
        assertThat(em.find(Offer.class, second).isDisabled()).isTrue();

        // A redelivered event finds nothing live and flips zero — no phantom commercials change.
        Result<Integer, CommercialsException> again =
                withdrawAllOffers.execute(new WithdrawAllOffersUseCase.Command(id));
        assertThat(((Result.Success<Integer, CommercialsException>) again).value()).isZero();
    }

    private UUID launch(UUID excursionId) {
        OfferInput input = new OfferInput(
                OfferKind.PERCENTAGE_DISCOUNT, 15, null, 0,
                LocalDate.of(2099, 1, 1), LocalDate.of(2099, 6, 30),
                LocalDate.of(2099, 1, 1), LocalDate.of(2099, 6, 30),
                List.of(), 0);
        Result<UUID, CommercialsException> launched =
                launchOffer.execute(new LaunchOfferUseCase.Command(excursionId, input));
        em.flush();
        return ((Result.Success<UUID, CommercialsException>) launched).value();
    }
}
