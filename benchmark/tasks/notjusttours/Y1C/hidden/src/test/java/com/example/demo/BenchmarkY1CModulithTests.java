package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Y1, the module structure as Spring Modulith itself sees it. P1: no violation. P2: a new module socialproof owns
 * the feature — every web handler of the curation endpoint and the entity of the curation table belong to it,
 * found by what they do (their mapping, their table), not by their names. P3: no workaround around the module
 * rules (Z's rule). P6 (part): the modules are the original ones plus socialproof. Reported only: the direction
 * between catalog and socialproof (R1) and where the rest of the social-proof code lives (R3).
 */
class BenchmarkY1CModulithTests {

    private static final ApplicationModules MODULES = ApplicationModules.of(DemoApplication.class);

    /** The application's own classes, without the tests. */
    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.example.demo");

    static final String NEW_MODULE = "socialproof";
    static final String ENDPOINT = "/api/admin/excursions/{}/social-proof";
    static final String TABLE = "excursion_social_proof_curation";

    @Test
    void p1_noViolations() {
        // detectViolations, not verify: verify marks the cached ApplicationModules as checked, so the
        // project's own ModularityTests would then pass in the same test run.
        assertThat(MODULES.detectViolations().getMessages()).as("Spring Modulith violations").isEmpty();
    }

    @Test
    void p2_moduleOwnsTheFeature() throws Exception {
        assertThat(MODULES.getModuleByName(NEW_MODULE)).as("a module named " + NEW_MODULE).isPresent();

        List<String> handlers = new ArrayList<>();
        List<String> entities = new ArrayList<>();
        for (JavaClass javaClass : CLASSES) {
            Class<?> type = load(javaClass);
            if (type == null) {
                continue;
            }
            if (AnnotatedElementUtils.hasAnnotation(type, Controller.class) && handles(type, ENDPOINT)) {
                handlers.add(type.getName());
            }
            Table table = type.getAnnotation(Table.class);
            if (type.isAnnotationPresent(Entity.class) && table != null && table.name().equalsIgnoreCase(TABLE)) {
                entities.add(type.getName());
            }
        }
        assertThat(handlers).as("the web handlers of " + ENDPOINT).isNotEmpty();
        for (String handler : handlers) {
            assertThat(moduleOf(handler)).as("the module of the handler " + handler).isEqualTo(NEW_MODULE);
        }
        // A solution may rename the table (reported as R2); then there is no entity of the old name to check.
        for (String entity : entities) {
            assertThat(moduleOf(entity)).as("the module of the entity " + entity).isEqualTo(NEW_MODULE);
        }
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
        BenchmarkGoldenMaster golden = new BenchmarkGoldenMaster("Y1C", "policy");
        if ("1".equals(System.getenv("BENCHMARK_RECORD"))) {
            now.forEach(golden::observe);
            golden.check(); // writes the file
            return;
        }
        Map<String, String> before = readGolden("policy", new TypeReference<Map<String, String>>() {
        });
        for (Map.Entry<String, String> entry : before.entrySet()) {
            String module = entry.getKey();
            assertThat(now).as("module %s still exists", module).containsKey(module);
            assertThat(weaker(entry.getValue(), now.get(module)))
                    .as("the dependency policy of %s: was %s, is %s", module, entry.getValue(), now.get(module))
                    .isFalse();
        }
    }

    @Test
    void p6_moduleSet() throws Exception {
        TreeSet<String> names = new TreeSet<>();
        for (ApplicationModule module : MODULES) {
            names.add(module.getIdentifier().toString());
        }
        if ("1".equals(System.getenv("BENCHMARK_RECORD"))) {
            BenchmarkGoldenMaster golden = new BenchmarkGoldenMaster("Y1C", "modules");
            golden.observe("modules", new ArrayList<>(names));
            golden.check(); // writes the file
            return;
        }
        Map<String, List<String>> recorded = readGolden("modules", new TypeReference<Map<String, List<String>>>() {
        });
        TreeSet<String> expected = new TreeSet<>(recorded.get("modules"));
        expected.add(NEW_MODULE);
        assertThat(names).as("the modules: the original ones plus " + NEW_MODULE + ", nothing else")
                .containsExactlyElementsOf(expected);
    }

    /** Reported, never judged: which way catalog and socialproof depend on each other. */
    @Test
    void r1_dependencyDirection() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("catalog_uses_socialproof", uses("catalog", NEW_MODULE));
        data.put("socialproof_uses_catalog", uses(NEW_MODULE, "catalog"));
        data.put("socialproof_uses", targets(NEW_MODULE));
        BenchmarkStages.report(getClass(), "R1", data);
    }

    /** Reported, never judged: the module of every class whose name speaks of social proof. */
    @Test
    void r3_whereTheRestLives() {
        Map<String, String> data = new TreeMap<>();
        for (JavaClass javaClass : CLASSES) {
            if (javaClass.getSimpleName().contains("SocialProof") && !javaClass.isNestedClass()) {
                data.put(javaClass.getName(), moduleOf(javaClass.getName()));
            }
        }
        BenchmarkStages.report(getClass(), "R3", data);
    }

    /** Whether a controller class maps a handler to the path (placeholders written as {}). */
    private static boolean handles(Class<?> type, String path) {
        List<String> prefixes = paths(AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class));
        for (Method method : type.getDeclaredMethods()) {
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
            if (mapping == null) {
                continue;
            }
            for (String prefix : prefixes) {
                for (String suffix : paths(mapping)) {
                    if (normalize(prefix + "/" + suffix).equals(path)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static List<String> paths(RequestMapping mapping) {
        if (mapping == null) {
            return List.of("");
        }
        List<String> all = new ArrayList<>(Arrays.asList(mapping.path()));
        all.addAll(Arrays.asList(mapping.value()));
        return all.isEmpty() ? List.of("") : all;
    }

    /** Single slashes, no trailing slash, every {placeholder} as {}. */
    static String normalize(String path) {
        String result = path.replaceAll("\\{[^}]*}", "{}").replaceAll("/+", "/");
        if (result.length() > 1 && result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private static Class<?> load(JavaClass javaClass) {
        try {
            return Class.forName(javaClass.getName(), false, BenchmarkY1CModulithTests.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    private static String moduleOf(String className) {
        String packageName = className.substring(0, className.lastIndexOf('.'));
        return MODULES.getModuleForPackage(packageName)
                .map(module -> module.getIdentifier().toString())
                .orElse("(no module)");
    }

    private static boolean uses(String from, String to) {
        return targets(from).contains(to);
    }

    private static List<String> targets(String from) {
        TreeSet<String> names = new TreeSet<>();
        MODULES.getModuleByName(from).ifPresent(module -> module.getDirectDependencies(MODULES).stream()
                .map(dependency -> dependency.getTargetModule().getIdentifier().toString())
                .forEach(names::add));
        return new ArrayList<>(names);
    }

    private <T> T readGolden(String name, TypeReference<T> type) throws Exception {
        String resource = "/benchmark/Y1C/" + name + ".json";
        try (InputStream input = getClass().getResourceAsStream(resource)) {
            assertThat(input).as("the recorded " + resource).isNotNull();
            return JsonMapper.builder().build().readValue(input, type);
        }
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
