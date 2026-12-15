package com.example.demo.security.internal.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/**
 * The dev profile carries an admin backdoor and an insecure auth cookie, and it is the committed default — so the
 * one thing that must never happen is it booting on a deployed service. These are the two cases that decide it.
 */
class DevProfileGuardTest {

    @Test
    void refusesToStartOnCloudRun() {
        MockEnvironment cloudRun = new MockEnvironment().withProperty("K_SERVICE", "notjusttours-backend");

        assertThatThrownBy(() -> new DevProfileGuard(cloudRun))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("notjusttours-backend")
                .hasMessageContaining("SPRING_PROFILES_ACTIVE=prod");
    }

    @Test
    void startsOnADeveloperMachine() {
        assertThatCode(() -> new DevProfileGuard(new MockEnvironment())).doesNotThrowAnyException();
    }

    /** An empty marker is not a deployment — it must not strand a developer whose shell exports a blank var. */
    @Test
    void treatsABlankMarkerAsAbsent() {
        MockEnvironment blank = new MockEnvironment().withProperty("K_SERVICE", "   ");

        assertThatCode(() -> new DevProfileGuard(blank)).doesNotThrowAnyException();
    }
}
