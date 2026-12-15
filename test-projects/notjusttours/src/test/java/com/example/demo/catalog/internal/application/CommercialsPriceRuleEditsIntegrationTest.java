package com.example.demo.catalog.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.application.usecases.commercial.pricing.IntroducePriceRuleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.pricing.RetirePriceRuleUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleStatus;
import com.example.demo.catalog.internal.domain.commercials.pricing.SharedPriceRule;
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

/** Smoke tests for the commercials price-rule edit use cases: introduce a rule, then retire it (and a missing-id retire). */
@SpringBootTest
class CommercialsPriceRuleEditsIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    IntroducePriceRuleUseCase introducePriceRule;

    @Autowired
    RetirePriceRuleUseCase retirePriceRule;

    /** Seeds a SHARED (per-person priced) excursion in EUR and returns its id. */
    private UUID seed() {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Price Rule Edits Test")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug("price-rule-edits-test").orElseThrow().id();
    }

    private static PriceRuleInput perPersonInput() {
        return new PriceRuleInput(
                "50.00", List.of(), LocalDate.of(2099, 1, 1), null, null, null, List.of(), 0);
    }

    @Test
    @Transactional
    void introducesAndRetiresAPriceRule() {
        UUID excursionId = seed();

        Result<UUID, CommercialsException> introduced =
                introducePriceRule.execute(new IntroducePriceRuleUseCase.Command(excursionId, perPersonInput()));
        em.flush();

        assertThat(introduced).isInstanceOf(Result.Success.class);
        UUID ruleId = ((Result.Success<UUID, CommercialsException>) introduced).value();

        PriceRule after = em.find(PriceRule.class, ruleId);
        assertThat(after).isInstanceOf(SharedPriceRule.class);
        assertThat(after.excursionId()).isEqualTo(excursionId);
        assertThat(after.status()).isEqualTo(PriceRuleStatus.ACTIVE);

        Result<Void, CommercialsException> retired =
                retirePriceRule.execute(new RetirePriceRuleUseCase.Command(excursionId, ruleId));
        em.flush();

        assertThat(retired).isInstanceOf(Result.Success.class);
        em.refresh(after);
        assertThat(after.status()).isEqualTo(PriceRuleStatus.INACTIVE);
        assertThat(after.deactivatedAt()).isNotNull();
    }

    @Test
    @Transactional
    void retiringAnUnknownPriceRuleFailsWithPriceRuleNotFound() {
        UUID excursionId = seed();

        Result<Void, CommercialsException> retired =
                retirePriceRule.execute(new RetirePriceRuleUseCase.Command(excursionId, UUID.randomUUID()));

        assertThat(retired).isInstanceOf(Result.Failure.class);
        assertThat(((Result.Failure<Void, CommercialsException>) retired).error())
                .isInstanceOf(CommercialsException.PriceRuleNotFound.class);
    }
}
