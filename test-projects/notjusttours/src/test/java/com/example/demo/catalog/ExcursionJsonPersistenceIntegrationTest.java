package com.example.demo.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.excursion.content.ContentEdit;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persistence round-trip for the {@code Excursion} aggregate against a real PostgreSQL (Testcontainers) — the
 * one thing H2 could never verify. It proves the {@code @JdbcTypeCode(SqlTypes.JSON)} columns (translated
 * content, the children-policy document, pax range) survive a write + reload through the Jackson-3
 * {@code JacksonJsonFormatMapper}, and that the {@code excursions} table itself is mappable end-to-end.
 */
@SpringBootTest
class ExcursionJsonPersistenceIntegrationTest {

    @Autowired
    EntityManager em;

    @Test
    @Transactional
    void excursionJsonColumnsRoundTrip() {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Sunset Felucca Cruise")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        excursion.updateContent(ContentEdit.ofShortDescription(
                new Translated<>(Map.of(Language.ENGLISH, "A calm evening sail."))));
        excursion.setPaxRange(new PaxRange(2, 8));
        excursion.addChildrenPolicy(ChildrenPolicy.create("Kids", ChildrenPolicyUsage.EXCURSION,
                List.of(new ChildAgeBand("child", 2, 11, 50, 0))));

        em.persist(excursion);
        em.flush();
        em.clear(); // drop the persistence context so the query below reloads from Postgres (exercises JSON reads)

        // A successful reload proves every @JdbcTypeCode(JSON) column deserialized through the Jackson-3
        // FormatMapper (the one thing H2 could never verify). The aggregate exposes no getters, so we just
        // assert it round-trips back without a mapping error.
        List<Excursion> reloaded = em.createQuery("select e from Excursion e", Excursion.class).getResultList();
        assertThat(reloaded).hasSize(1);
    }
}
