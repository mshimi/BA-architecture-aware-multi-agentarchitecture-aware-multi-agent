package com.example.demo.iam.internal.domain.cleanup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CleanupWindowTest {

    private static final Instant NOW = Instant.parse("2026-09-16T10:00:00Z");

    @Test
    void defaultWindowIncludesBothBoundariesAndExcludesOutsideAccounts() {
        var window = new CleanupWindow(NOW, 168, 24);

        assertThat(window.createdFrom())
                .isEqualTo(Instant.parse("2026-09-09T10:00:00Z"));
        assertThat(window.createdThrough())
                .isEqualTo(Instant.parse("2026-09-15T10:00:00Z"));
        assertThat(window.includes(window.createdFrom())).isTrue();
        assertThat(window.includes(window.createdThrough())).isTrue();
        assertThat(window.includes(window.createdFrom().minusNanos(1000))).isFalse();
        assertThat(window.includes(window.createdThrough().plusNanos(1000))).isFalse();
        assertThat(window.includes(null)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"0,0", "8761,24", "168,-1", "24,24", "24,25"})
    void rejectsInvalidFilters(int createdWithinHours, int minimumAgeHours) {
        assertThatIllegalArgumentException().isThrownBy(
                () -> new CleanupWindow(NOW, createdWithinHours, minimumAgeHours));
    }

    @Test
    void supportsZeroMinimumAgeAndNormalizesDatabasePrecision() {
        var window = new CleanupWindow(NOW.plusNanos(123456789), 1, 0);

        assertThat(window.asOf()).isEqualTo(NOW.plusNanos(123456000));
        assertThat(window.createdThrough()).isEqualTo(window.asOf());
        assertThat(window.includes(window.asOf())).isTrue();
    }
}
