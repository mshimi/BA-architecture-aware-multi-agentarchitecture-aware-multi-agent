package com.example.demo.security.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The per-address mail cap: five sends pass, the sixth is refused, addresses are independent and case-blind. */
class EmailSendRateLimitTest {

    @Test
    void fiveSendsPassTheSixthIsRefused() {
        EmailSendRateLimit limit = new EmailSendRateLimit();
        for (int send = 1; send <= 5; send++) {
            assertThat(limit.tryAcquire("victim@example.com")).as("send %d", send).isTrue();
        }
        assertThat(limit.tryAcquire("victim@example.com")).isFalse();
    }

    @Test
    void addressesAreThrottledIndependently() {
        EmailSendRateLimit limit = new EmailSendRateLimit();
        for (int send = 0; send < 6; send++) {
            limit.tryAcquire("victim@example.com");
        }
        assertThat(limit.tryAcquire("other@example.com")).isTrue();
    }

    @Test
    void caseAndWhitespaceDoNotMintFreshBudgets() {
        EmailSendRateLimit limit = new EmailSendRateLimit();
        for (int send = 0; send < 5; send++) {
            limit.tryAcquire("Victim@Example.com");
        }
        assertThat(limit.tryAcquire("  victim@example.COM  ")).isFalse();
    }
}
