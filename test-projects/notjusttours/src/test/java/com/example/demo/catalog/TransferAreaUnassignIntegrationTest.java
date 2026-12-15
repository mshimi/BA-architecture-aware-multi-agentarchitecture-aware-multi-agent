package com.example.demo.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.application.usecases.excursion.transfer.UnassignAreaTransferUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exercises the {@code area_transfers} jsonb "find excursions with a transfer rule for area X" query and the
 * reuse of {@link UnassignAreaTransferUseCase} — the reconciliation the transfer-area deactivation listener
 * drives — end-to-end against a real PostgreSQL (Testcontainers).
 */
@SpringBootTest
class TransferAreaUnassignIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionRepository excursions;

    @Autowired
    UnassignAreaTransferUseCase unassign;

    @Test
    @Transactional
    void findsAndUnassignsTheTransferRuleForAnArea() {
        UUID id = UUID.randomUUID();
        UUID areaId = UUID.randomUUID();

        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Reef Snorkeling")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .id(id)
                .areaTransfers(List.of(new ExcursionBuilder.AreaTransferInput(
                        areaId, new BigDecimal("10.00"), PickupTimeWindow.of(30, 45))))
                .build();
        em.persist(excursion);
        em.flush();

        assertThat(excursions.findIdsWithTransferArea(areaId)).contains(id);

        unassign.execute(new UnassignAreaTransferUseCase.Command(id, null, areaId));
        em.flush();
        em.clear();

        assertThat(excursions.findIdsWithTransferArea(areaId)).doesNotContain(id);
    }
}
