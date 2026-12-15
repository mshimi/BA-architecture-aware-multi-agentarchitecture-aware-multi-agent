package com.example.demo.catalog.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.application.usecases.commercial.offer.LaunchOfferUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.offer.WithdrawOfferUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.offer.Offer;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferInput;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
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

/** Smoke tests for the commercials offer edit use cases: launch an offer, then withdraw it (and a missing-id withdraw). */
@SpringBootTest
class CommercialsOfferEditsIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    LaunchOfferUseCase launchOffer;

    @Autowired
    WithdrawOfferUseCase withdrawOffer;

    private UUID seed() {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Offer Edits Test")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug("offer-edits-test").orElseThrow().id();
    }

    private static OfferInput percentageInput() {
        return new OfferInput(
                OfferKind.PERCENTAGE_DISCOUNT, 15, null, 0,
                LocalDate.of(2099, 1, 1), LocalDate.of(2099, 6, 30),
                LocalDate.of(2099, 1, 1), LocalDate.of(2099, 6, 30),
                List.of(), 0);
    }

    @Test
    @Transactional
    void launchesAndWithdrawsAnOffer() {
        UUID excursionId = seed();

        Result<UUID, CommercialsException> launched =
                launchOffer.execute(new LaunchOfferUseCase.Command(excursionId, percentageInput()));
        em.flush();

        assertThat(launched).isInstanceOf(Result.Success.class);
        UUID offerId = ((Result.Success<UUID, CommercialsException>) launched).value();

        Offer after = em.find(Offer.class, offerId);
        assertThat(after).isNotNull();
        assertThat(after.excursionId()).isEqualTo(excursionId);
        assertThat(after.kind()).isEqualTo(OfferKind.PERCENTAGE_DISCOUNT);
        assertThat(after.isDisabled()).isFalse();

        Result<Void, CommercialsException> withdrawn =
                withdrawOffer.execute(new WithdrawOfferUseCase.Command(excursionId, offerId));
        em.flush();

        assertThat(withdrawn).isInstanceOf(Result.Success.class);
        em.refresh(after);
        assertThat(after.isDisabled()).isTrue();
    }

    @Test
    @Transactional
    void withdrawingAnUnknownOfferFailsWithOfferNotFound() {
        UUID excursionId = seed();

        Result<Void, CommercialsException> withdrawn =
                withdrawOffer.execute(new WithdrawOfferUseCase.Command(excursionId, UUID.randomUUID()));

        assertThat(withdrawn).isInstanceOf(Result.Failure.class);
        assertThat(((Result.Failure<Void, CommercialsException>) withdrawn).error())
                .isInstanceOf(CommercialsException.OfferNotFound.class);
    }
}
