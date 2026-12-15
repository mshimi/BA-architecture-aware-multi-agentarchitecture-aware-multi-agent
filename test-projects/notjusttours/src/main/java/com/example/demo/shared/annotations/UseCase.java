package com.example.demo.shared.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.core.annotation.AliasFor;
import org.springframework.stereotype.Service;

/**
 * Stereotype marking an application <em>use case</em> implementation.
 *
 * <p>Meta-annotated with {@link Service}, so a class annotated with {@code @UseCase} is detected by
 * component scanning and registered as a Spring bean exactly like a {@code @Service} — it just
 * carries clearer domain intent for the application layer.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Service
public @interface UseCase {

    /** The bean name; aliases {@link Service#value()}. */
    @AliasFor(annotation = Service.class)
    String value() default "";
}