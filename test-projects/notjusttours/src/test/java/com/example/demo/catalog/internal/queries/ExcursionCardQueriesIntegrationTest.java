package com.example.demo.catalog.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.ExcursionCardQueries;
import com.example.demo.catalog.ExcursionCardQueries.ExcursionCard;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.live.FromPrice;
import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.LiveExcursionRepository;
import com.example.demo.catalog.internal.domain.live.SocialProof;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exercises the public {@link ExcursionCardQueries#liveCard} port (backed by {@link CachingExcursionCardQueries} →
 * {@link LiveExcursionQueries#getByExcursionId}) against a real PostgreSQL (Testcontainers): a live excursion's card
 * carries its display fields, a removed excursion (and an unknown one) has no card — the freshness gate the cart uses.
 */
@SpringBootTest
class ExcursionCardQueriesIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    LiveExcursionRepository liveRepository;

    @Autowired
    ExcursionCardQueries cardQueries;

    @Test
    @Transactional
    void liveCardReturnsTheDisplayFieldsForALiveExcursion() {
        UUID cityId = UUID.randomUUID();
        UUID excursionId = persistExcursion(cityId);
        String slug = slugOf(excursionId);
        liveRepository.save(LiveExcursion.create(excursionId, slug, ExcursionType.PRIVATE,
                TransferRequirement.OPTIONAL, ConfirmationMode.INSTANT,
                FromPrice.of(new BigDecimal("100.00"), Currency.EUR), new BigDecimal("100.00"), List.of(), SocialProof.none()));
        em.flush();
        em.clear();

        Optional<ExcursionCard> card = cardQueries.liveCard(excursionId);

        assertThat(card).isPresent();
        assertThat(card.get().excursionId()).isEqualTo(excursionId);
        assertThat(card.get().slug()).isEqualTo(slug);
        assertThat(card.get().title().get(Language.ENGLISH)).isEqualTo("Card Excursion");
        assertThat(card.get().type()).isEqualTo(ExcursionCardQueries.ExcursionType.PRIVATE);
        assertThat(card.get().cityId()).isEqualTo(cityId);
    }

    @Test
    @Transactional
    void liveCardIsEmptyForARemovedExcursion() {
        UUID excursionId = persistExcursion(UUID.randomUUID());
        String slug = slugOf(excursionId);
        LiveExcursion live = LiveExcursion.create(excursionId, slug, ExcursionType.SHARED,
                TransferRequirement.OPTIONAL, ConfirmationMode.INSTANT,
                FromPrice.of(new BigDecimal("100.00"), Currency.EUR), new BigDecimal("100.00"), List.of(), SocialProof.none());
        live.takeOffSale(); // REMOVED — no longer a live card
        liveRepository.save(live);
        em.flush();
        em.clear();

        assertThat(cardQueries.liveCard(excursionId)).isEmpty();
    }

    @Test
    void liveCardIsEmptyForAnUnknownExcursion() {
        assertThat(cardQueries.liveCard(UUID.randomUUID())).isEmpty();
    }

    private UUID persistExcursion(UUID cityId) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Card Excursion")),
                        ExcursionType.PRIVATE, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        excursion.setCity(cityId);
        em.persist(excursion);
        em.flush();
        return em.createQuery("select e.id from Excursion e", UUID.class).getSingleResult();
    }

    private String slugOf(UUID excursionId) {
        return em.createQuery("select e.slug.value from Excursion e where e.id = :id", String.class)
                .setParameter("id", excursionId)
                .getSingleResult();
    }
}
