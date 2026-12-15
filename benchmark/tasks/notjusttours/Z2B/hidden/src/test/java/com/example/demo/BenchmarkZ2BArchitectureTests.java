package com.example.demo;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.NamedInterface;

/**
 * Z2, P6: the repair changes only what it needs. Spring Modulith reads the modules; which module uses which
 * other module, and how, must be the same as in the original program (see BenchmarkGoldenMaster) for every
 * module the repair does not involve. catalog and fulfilment are involved by the task, shared because a port moved
 * there is a legitimate repair; their dependencies are checked by the other properties, not by this golden.
 */
class BenchmarkZ2BArchitectureTests {

    private static final Set<String> INVOLVED = Set.of("catalog", "fulfilment", "shared");

    @Test
    void p6_uninvolvedModulesUnchanged() throws Exception {
        ApplicationModules modules = ApplicationModules.of(DemoApplication.class);
        BenchmarkGoldenMaster golden = new BenchmarkGoldenMaster("Z2B", "architecture");
        List<ApplicationModule> sorted = modules.stream()
                .sorted(Comparator.comparing(module -> module.getIdentifier().toString()))
                .toList();
        for (ApplicationModule module : sorted) {
            String name = module.getIdentifier().toString();
            if (INVOLVED.contains(name)) {
                continue;
            }
            Map<String, Object> seen = new LinkedHashMap<>();
            seen.put("named interfaces", module.getNamedInterfaces().stream()
                    .map(NamedInterface::getName)
                    .sorted()
                    .toList());
            seen.put("uses", module.getDirectDependencies(modules).stream()
                    .map(dependency -> dependency.getTargetModule().getIdentifier() + " ("
                            + dependency.getDependencyType() + ")")
                    .distinct()
                    .sorted()
                    .toList());
            golden.observe(name, seen);
        }
        golden.check();
    }
}
