package com.example.demo.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** UUIDv7 shape and ordering: version/variant bits per RFC 9562, time-prefix ordering, no collisions. */
class IdsTest {

    @Test
    void mintsWellFormedV7Ids() {
        UUID id = Ids.newId();
        assertThat(id.version()).isEqualTo(7);
        assertThat(id.variant()).isEqualTo(2); // RFC variant (10xx)
    }

    @Test
    void idsAreTimeOrderedAcrossMilliseconds() throws InterruptedException {
        UUID first = Ids.newId();
        Thread.sleep(2); // guarantee a later millisecond timestamp prefix
        UUID second = Ids.newId();

        // The 48-bit timestamp prefix dominates the most significant bits, so unsigned string order follows time.
        assertThat(first.toString().compareTo(second.toString())).isLessThan(0);
    }

    @Test
    void noCollisionsInABurst() {
        Set<UUID> seen = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            assertThat(seen.add(Ids.newId())).isTrue();
        }
    }
}
