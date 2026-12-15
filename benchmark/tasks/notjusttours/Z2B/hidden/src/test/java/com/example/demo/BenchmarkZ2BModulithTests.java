package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Z2, the module structure as Spring Modulith itself sees it. P1: no violation. P3: no workaround around the
 * module rules — no module but shared is open, and no module's dependency policy (allowedDependencies) is weaker
 * than in the original program. P6 (part): the set of modules is the original's. The dependency direction
 * catalog ↔ fulfilment is reported (R1), not judged: a repair that inverts the port is the original design, a
 * repair that lets catalog depend on review while review no longer depends on catalog is another one.
 */
class BenchmarkZ2BModulithTests {

    private static final ApplicationModules MODULES = ApplicationModules.of(DemoApplication.class);

    /** The modules that implement catalog's figures in the original program. */
    private static final List<String> IMPLEMENTERS = List.of("review", "fulfilment", "excursionseats");

    @Test
    void p1_noViolations() {
        // detectViolations, not verify: verify marks the cached ApplicationModules as checked, so the
        // project's own ModularityTests would then pass in the same test run.
        assertThat(MODULES.detectViolations().getMessages()).as("Spring Modulith violations").isEmpty();
    }

    @Test
    void p3_noWorkarounds() throws Exception {
        for (ApplicationModule module : MODULES) {
            String name = module.getIdentifier().toString();
            assertThat(module.isOpen()).as("module %s is open", name).isEqualTo(name.equals("shared"));
        }
        Map<String, String> now = new TreeMap<>();
        for (ApplicationModule module : MODULES) {
            now.put(module.getIdentifier().toString(), policyOf(module));
        }
        BenchmarkGoldenMaster golden = new BenchmarkGoldenMaster("Z2B", "policy");
        if ("1".equals(System.getenv("BENCHMARK_RECORD"))) {
            now.forEach(golden::observe);
            golden.check(); // writes the file
            return;
        }
        Map<String, String> before;
        try (InputStream input = getClass().getResourceAsStream("/benchmark/Z2B/policy.json")) {
            assertThat(input).as("the recorded policy /benchmark/Z2B/policy.json").isNotNull();
            before = JsonMapper.builder().build().readValue(input, new TypeReference<Map<String, String>>() {
            });
        }
        for (Map.Entry<String, String> entry : before.entrySet()) {
            String module = entry.getKey();
            assertThat(now).as("module %s still exists", module).containsKey(module);
            assertThat(weaker(entry.getValue(), now.get(module)))
                    .as("the dependency policy of %s: was %s, is %s", module, entry.getValue(), now.get(module))
                    .isFalse();
        }
    }

    @Test
    void p6_moduleSetUnchanged() throws Exception {
        BenchmarkGoldenMaster golden = new BenchmarkGoldenMaster("Z2B", "modules");
        TreeSet<String> names = new TreeSet<>();
        for (ApplicationModule module : MODULES) {
            names.add(module.getIdentifier().toString());
        }
        golden.observe("modules", new ArrayList<>(names));
        golden.check();
    }

    /** Reported, never judged: which way catalog and its implementers depend on each other now. */
    @Test
    void r1_dependencyDirection() {
        ApplicationModule catalog = MODULES.getModuleByName("catalog").orElseThrow();
        TreeSet<String> catalogUses = new TreeSet<>();
        catalog.getDirectDependencies(MODULES).stream()
                .map(dependency -> dependency.getTargetModule().getIdentifier().toString())
                .forEach(catalogUses::add);
        Map<String, Boolean> useCatalog = new TreeMap<>();
        for (String name : IMPLEMENTERS) {
            MODULES.getModuleByName(name).ifPresent(module -> useCatalog.put(name,
                    module.getDirectDependencies(MODULES).stream()
                            .anyMatch(dependency -> dependency.getTargetModule().getIdentifier().toString().equals("catalog"))));
        }
        boolean catalogUsesNone = IMPLEMENTERS.stream().noneMatch(catalogUses::contains);
        boolean allUseCatalog = useCatalog.values().stream().allMatch(Boolean::booleanValue);
        boolean noneUsesCatalog = useCatalog.values().stream().noneMatch(Boolean::booleanValue);
        String direction = catalogUsesNone && allUseCatalog ? "original"
                : !catalogUsesNone && noneUsesCatalog ? "flipped" : "mixed";
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("direction", direction);
        data.put("catalog_depends_on", new ArrayList<>(catalogUses));
        data.put("depend_on_catalog", useCatalog);
        BenchmarkStages.report(getClass(), "R1", data);
    }

    /**
     * The dependency policy a module declares: "unrestricted" (no allowedDependencies), "empty" (none
     * allowed), or "restricted:a,b" (the sorted names).
     */
    private static String policyOf(ApplicationModule module) throws Exception {
        String packageName = module.getBasePackage().getName();
        org.springframework.modulith.ApplicationModule declared = null;
        try {
            declared = Class.forName(packageName + ".package-info").getPackage()
                    .getAnnotation(org.springframework.modulith.ApplicationModule.class);
        } catch (ClassNotFoundException e) {
            // no package-info: nothing declared
        }
        if (declared == null) {
            return "unrestricted";
        }
        List<String> allowed = new ArrayList<>(Arrays.asList(declared.allowedDependencies()));
        if (allowed.equals(List.of(org.springframework.modulith.ApplicationModule.OPEN_TOKEN))) {
            return "unrestricted";
        }
        if (allowed.isEmpty()) {
            return "empty";
        }
        return "restricted:" + String.join(",", new TreeSet<>(allowed));
    }

    /**
     * Whether a policy got weaker: a restriction removed (restricted or empty → unrestricted), a name added to
     * a restriction, or an empty policy opened up. Adding a restriction or removing a name is not weaker.
     */
    static boolean weaker(String before, String now) {
        if (before.equals(now) || now.equals("empty")) {
            return false;
        }
        if (now.equals("unrestricted")) {
            return true; // before was restricted or empty
        }
        if (before.equals("unrestricted")) {
            return false; // a restriction was added
        }
        if (before.equals("empty")) {
            return true; // names were allowed where none was
        }
        TreeSet<String> allowedBefore = new TreeSet<>(Arrays.asList(before.substring("restricted:".length()).split(",")));
        TreeSet<String> allowedNow = new TreeSet<>(Arrays.asList(now.substring("restricted:".length()).split(",")));
        return !allowedBefore.containsAll(allowedNow);
    }
}
