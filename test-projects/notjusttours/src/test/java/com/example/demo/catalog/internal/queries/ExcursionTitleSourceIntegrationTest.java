package com.example.demo.catalog.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import com.example.demo.markup.ExcursionTitleSource;
import com.example.demo.markup.ExcursionTitleSource.ExcursionTitle;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exercises {@code markup}'s inbound {@link ExcursionTitleSource} SPI as catalog implements it
 * ({@link ExcursionTitleSourceHandler} → {@link ExcursionQueries#titlesByIds}) against a real PostgreSQL.
 *
 * <p>The publication assertion is the point of the port: {@link com.example.demo.catalog.ExcursionCardQueries} and
 * {@link com.example.demo.catalog.ExcursionSnapshotQueries} answer only for live excursions, and a markup rule may
 * be staged against one that has never been published. If this ever starts filtering on live state, the admin
 * markups list silently falls back to raw ids for exactly the rules an admin is mid-way through setting up.
 */
@SpringBootTest
class ExcursionTitleSourceIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionTitleSource titles;

    @Test
    @Transactional
    void resolvesTheTitleOfANeverPublishedExcursion() {
        UUID excursionId = persistExcursion("Draft Excursion");
        em.clear();

        List<ExcursionTitle> resolved = titles.titlesByIds(Set.of(excursionId));

        assertThat(resolved).hasSize(1);
        assertThat(resolved.getFirst().excursionId()).isEqualTo(excursionId);
        assertThat(resolved.getFirst().slug()).isNotBlank();
        assertThat(resolved.getFirst().title().get(Language.ENGLISH)).isEqualTo("Draft Excursion");
    }

    @Test
    @Transactional
    void resolvesEveryKnownIdInOneCallAndSkipsTheUnknownOnes() {
        UUID first = persistExcursion("First Excursion");
        UUID second = persistExcursion("Second Excursion");
        UUID unknown = UUID.randomUUID();
        em.clear();

        List<ExcursionTitle> resolved = titles.titlesByIds(List.of(first, second, unknown));

        assertThat(resolved).extracting(ExcursionTitle::excursionId).containsExactlyInAnyOrder(first, second);
        assertThat(resolved).extracting(t -> t.title().get(Language.ENGLISH))
                .containsExactlyInAnyOrder("First Excursion", "Second Excursion");
    }

    @Test
    void returnsEmptyForAnEmptyIdSet() {
        assertThat(titles.titlesByIds(List.of())).isEmpty();
    }

    private UUID persistExcursion(String englishTitle) {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, englishTitle)),
                        ExcursionType.PRIVATE, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        excursion.setCity(UUID.randomUUID());
        em.persist(excursion);
        em.flush();
        return excursion.id();
    }
}
