package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class CatalogTicketSnapshotCompatibilityTest {
    @Test void existingSnapshotsWithoutOriginRemainReadable() {
        var codec=new GygSnapshotCodec();
        var individual=codec.read("""
            {"kind":"individual","categories":[{"category":"ADULT","ages":{"from":18,"to":120},
            "ticketsPerBooking":{"minimum":0,"maximum":20},"sourceFare":"ADULT"}],
            "participantsPerBooking":{"minimum":1,"maximum":20}}
            """,TicketingPolicy.class);
        var group=codec.read("""
            {"kind":"group","participantsPerGroup":{"minimum":1,"maximum":20},"groupsPerBooking":{"minimum":1,"maximum":1}}
            """,TicketingPolicy.class);
        assertThat(individual.fromCatalog()).isFalse();assertThat(group.fromCatalog()).isFalse();
        assertThat(codec.read(codec.write(individual),TicketingPolicy.class)).isEqualTo(individual);
    }
}
