# Spring Modulith analyzer: open issues

State: 2026-10-07. Checked against Spring Modulith itself (`ApplicationModules`, `ApplicationModulesExporter`, `detectViolations`) in versions 1.3.1, 2.0.5, 2.0.6 and 2.1.1. Also checked against jdeps and ArchUnit. These are all identical on notjusttours, spring-modulith-with-ddd and spring-modular-monolith:
- modules: 31, 3, 7
- dependency pairs: 150, 2, 8
- exposed types: 845, 4, 19
- dependency kinds: 150, 2, 8
- violations: 0 = 0

| # | Issue | Why it matters | Fix | Effort |
|---|---|---|---|---|
| M1 | **Violation detection has never been checked against a real violation.** All sample projects have 0 violations, so the oracle has only confirmed "0 = 0". | **The biggest validity gap.** Violations are central for the team manager model. | Build small test projects that break each rule: a cycle, access to an internal type, a dependency outside `allowedDependencies`, an invalid named-interface or sub-module reference. Run Spring Modulith's `detectViolations()` on them (in a scratch folder) and compare kind, modules and types with the `violations` folder. Keep the projects as golden tests. | medium |
| M2 | **Nested modules, shared modules (`@Modulithic(sharedModules = …)`) and initializers** (`ApplicationModuleInitializer`) are not modeled. Spring Modulith exports all three. | None of the samples use them, so they are untested. | Read them, add them to `Module`, and check them against the exporter on a test project that uses them | medium |
| M3 | **jMolecules annotations aren't counted.** Spring Modulith counts a jMolecules `@DomainEventHandler` method as `event_listener` (`DependencyType.forCodeUnit`). | Projects using jMolecules would get `default` instead | Add the annotation to `listenerAnnotations` in `java/springboot/events/islistener.go` (the trace uses the same list) | small |
| M4 | **A custom detection strategy** (a Java class in `spring.modulith.detection-strategy`) can't be applied, because no Java may run. | | Stays a warning (analyze.go) | – |
| M5 | **Newer Spring Modulith versions:** the rules are checked up to 2.1.x, and a newer version gets a warning (`checkedMajor`/`checkedMinor` in versionwarning.go). | A new version may change the rules | Re-run the oracle check (see `ri-vs-oracle-notjusttours.md`, section 8), then raise `checkedMinor` | small per version |
| M6 | **Event publication and externalization** (`@Externalized`, the event publication registry) are not in the data. | Useful for design decisions about events between modules | Read `@Externalized` on event types and the registry settings as facts of the module | medium |

Rules for every fix:
- Compare with Spring Modulith again using `full_modules.py` and `kinds_compare.py` (scratch folder).
- Update the regression goldens only after the diff has been checked.
