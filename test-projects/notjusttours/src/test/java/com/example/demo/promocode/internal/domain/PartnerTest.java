package com.example.demo.promocode.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The worker ↔ agency invariants of {@link Partner} and its one-way deactivation. */
class PartnerTest {

    private static final UUID ADMIN = UUID.randomUUID();

    @Test
    void aWorkerRequiresAnAgency() {
        UUID agencyId = UUID.randomUUID();
        Partner worker = Partner.worker(agencyId, "Mona Worker", " +20 100 ", null, ADMIN);

        assertThat(worker.type()).isEqualTo(Partner.PartnerType.AGENCY_WORKER);
        assertThat(worker.agencyId()).isEqualTo(agencyId);
        assertThat(worker.phone()).isEqualTo("+20 100");
        assertThat(worker.isActive()).isTrue();

        assertThatThrownBy(() -> Partner.worker(null, "No Agency", null, null, ADMIN))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aPromoterHasNoAgency() {
        Partner promoter = Partner.promoter("Sam Street", null, "beach strip", ADMIN);

        assertThat(promoter.type()).isEqualTo(Partner.PartnerType.STREET_PROMOTER);
        assertThat(promoter.agencyId()).isNull();
        assertThat(promoter.note()).isEqualTo("beach strip");
    }

    @Test
    void deactivateIsOneWay() {
        Partner promoter = Partner.promoter("Sam Street", null, null, ADMIN);

        assertThat(promoter.deactivate(ADMIN)).isTrue();
        assertThat(promoter.deactivate(ADMIN)).isFalse();
        assertThat(promoter.isActive()).isFalse();
        assertThat(promoter.deactivatedAt()).isNotNull();
    }
}
