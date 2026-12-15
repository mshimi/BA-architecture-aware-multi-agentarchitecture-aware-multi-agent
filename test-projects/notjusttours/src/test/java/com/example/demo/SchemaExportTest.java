package com.example.demo;

import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.tool.schema.spi.DelayedDropRegistryNotAvailableImpl;
import org.hibernate.tool.schema.spi.SchemaManagementToolCoordinator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.hibernate.SpringImplicitNamingStrategy;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

/**
 * Not a real test — a build helper that exports Hibernate's schema DDL (from entity metadata, PostgreSQL
 * dialect) to {@code src/main/resources/db/create.sql}. That committed DDL is what jOOQ's code generator
 * parses ({@code DDLDatabase}) for the excursion read side's typed meta-model.
 *
 * <p><strong>Offline on purpose.</strong> The previous incarnation was a {@code @SpringBootTest}, which
 * booted the full context and therefore needed the Testcontainers datasource — a Docker daemon — just to
 * write a text file. This one builds the Hibernate metadata directly: {@code @Entity} classes (plus the
 * Spring Modulith event-publication entities, which Boot would otherwise contribute via auto-configuration)
 * and {@code @Converter} classes are scanned from the classpath, and the export runs with
 * {@code ALLOW_METADATA_ON_BOOT=false} so no connection is ever attempted. Boot's naming strategies are set
 * explicitly — they are what turn {@code fooBar} into {@code foo_bar} — so the output matches what the
 * running application maps against.
 *
 * <p><strong>Explicitly invoked only</strong> — {@code mvn test -Dtest=SchemaExportTest -Dschema.export=true}.
 * A plain {@code mvn test} must not rewrite files under {@code src/main}: it left the working tree dirty on
 * every build, and silently re-diverged {@code create.sql} from the schema history.
 *
 * <p>The export always starts from a deleted target: Hibernate's script export APPENDS, and a doubled dump
 * makes jOOQ's parser fail with "table already exists".
 */
@EnabledIfSystemProperty(named = "schema.export", matches = "true",
        disabledReason = "writes into src/main/resources — run explicitly with -Dschema.export=true")
class SchemaExportTest {

    private static final Path TARGET = Path.of("src/main/resources/db/create.sql");

    /** The Modulith event registry's entities — auto-configured in the app, so not under our base package. */
    private static final List<String> MODULITH_EVENT_ENTITIES = List.of(
            "org.springframework.modulith.events.jpa.JpaEventPublication",
            "org.springframework.modulith.events.jpa.updating.DefaultJpaEventPublication",
            "org.springframework.modulith.events.jpa.archiving.ArchivedJpaEventPublication");

    @Test
    void exportSchema() throws IOException, ClassNotFoundException {
        Files.deleteIfExists(TARGET);

        StandardServiceRegistry registry = new StandardServiceRegistryBuilder()
                .applySetting(AvailableSettings.DIALECT, "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting(AvailableSettings.ALLOW_METADATA_ON_BOOT, "false")
                .applySetting(AvailableSettings.PHYSICAL_NAMING_STRATEGY,
                        CamelCaseToUnderscoresNamingStrategy.class.getName())
                .applySetting(AvailableSettings.IMPLICIT_NAMING_STRATEGY,
                        SpringImplicitNamingStrategy.class.getName())
                .build();

        MetadataSources sources = new MetadataSources(registry);
        for (Class<?> type : scan(Entity.class)) {
            sources.addAnnotatedClass(type);
        }
        for (Class<?> type : scan(Converter.class)) {
            sources.addAnnotatedClass(type); // autoApply converters decide column types (e.g. Translated)
        }
        for (String modulithEntity : MODULITH_EVENT_ENTITIES) {
            sources.addAnnotatedClass(Class.forName(modulithEntity));
        }
        // The runtime persistence unit reads META-INF/orm.xml implicitly (the serialized_event → text
        // override on the Modulith entities); the offline MetadataSources does not, so feed it by hand
        // or the exported DDL silently disagrees with what the application boots.
        sources.addResource("META-INF/orm.xml");
        Metadata metadata = sources.buildMetadata();

        // The same machinery Hibernate runs at EMF boot when the JPA schema-generation properties are set —
        // scripts-only action, so no connection is ever opened.
        SchemaManagementToolCoordinator.process(metadata, registry, Map.of(
                AvailableSettings.JAKARTA_HBM2DDL_SCRIPTS_ACTION, "create",
                AvailableSettings.JAKARTA_HBM2DDL_DATABASE_ACTION, "none",
                AvailableSettings.JAKARTA_HBM2DDL_SCRIPTS_CREATE_TARGET, TARGET.toString(),
                AvailableSettings.HBM2DDL_DELIMITER, ";"),
                DelayedDropRegistryNotAvailableImpl.INSTANCE);

        if (!Files.exists(TARGET) || Files.size(TARGET) == 0) {
            throw new IllegalStateException("schema export produced no DDL at " + TARGET);
        }
    }

    private static List<Class<?>> scan(Class<? extends java.lang.annotation.Annotation> annotation)
            throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(annotation));
        List<Class<?>> types = new ArrayList<>();
        for (BeanDefinition candidate : scanner.findCandidateComponents("com.example.demo")) {
            types.add(Class.forName(candidate.getBeanClassName()));
        }
        types.sort(Comparator.comparing(Class::getName)); // deterministic export order
        return types;
    }
}
