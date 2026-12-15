package com.example.demo;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * The module-structure gate: no cross-module {@code internal} access, no dependency cycles.
 *
 * <p><strong>Why {@code detectViolations()} and not {@code verify()}:</strong> {@code ApplicationModules}
 * instances are memoized in a JVM-wide static cache, and {@code verify()} sets a {@code verified} flag on
 * the shared instance <em>before</em> throwing. Every {@code @ApplicationModuleTest} in the suite calls
 * {@code verify()} on that same cached instance while bootstrapping — so in a full {@code mvn test} run,
 * whichever of them runs first flips the flag, and a {@code verify()}-based gate here would short-circuit
 * green even with a live violation (observed: a module cycle reported standalone was invisible in the full
 * suite). {@code detectViolations()} has no such short-circuit; it re-checks every time.
 */
class ModularityTests {

    @Test
    void verifiesModuleStructure() {
        ApplicationModules.of(DemoApplication.class).detectViolations().throwIfPresent();
    }
}
