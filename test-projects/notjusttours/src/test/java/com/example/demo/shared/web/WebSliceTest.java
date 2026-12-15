package com.example.demo.shared.web;

import com.example.demo.currency.CurrencyQueries;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.mockito.Mockito;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AliasFor;

/**
 * The house {@code @WebMvcTest} slice (CC-7): {@code @WebSliceTest(MyController.class)} boots ONE
 * controller with MockMvc, no datasource, no Docker — collaborators are {@code @MockitoBean}s. This
 * annotation exists because a bare {@code @WebMvcTest} pulls every {@code @ControllerAdvice},
 * {@code Filter} and {@code WebMvcConfigurer} in the application into the slice, and two of them drag
 * infrastructure no slice wants:
 *
 * <ul>
 *   <li>catalog's storefront visit-tracking advice (needs {@code TokenService} + a transaction manager)
 *       — excluded by regex because the class is package-private to catalog;</li>
 *   <li>security's {@code internal.config} filters (rate limiting needs its properties bean; the chain
 *       is off in slices anyway via {@code addFilters = false} — the admin path rules are the security
 *       module's own contract, tested by its integration tests).</li>
 * </ul>
 *
 * <p>The shared {@code ApiErrorAdvice} stays in, so error-mapping assertions work. If a future
 * cross-cutting web bean breaks slice bootstrapping, extend the pattern HERE — never per test.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@WebMvcTest(excludeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
        pattern = "com\\.example\\.demo\\.(catalog\\.internal\\.web\\.storefront|security\\.internal)\\..*"))
@AutoConfigureMockMvc(addFilters = false)
@Import(WebSliceTest.SharedResolverStubs.class)
public @interface WebSliceTest {

    /**
     * The shared argument-resolver configs ride into every slice as {@code WebMvcConfigurer}s, and
     * {@code SelectedCurrencyWebConfig} needs a {@link CurrencyQueries} bean. A test that asserts on
     * currency resolution overrides this stub with its own {@code @MockitoBean}.
     */
    @TestConfiguration
    class SharedResolverStubs {

        @Bean
        CurrencyQueries webSliceCurrencyQueriesStub() {
            return Mockito.mock(CurrencyQueries.class);
        }
    }

    /** The controller(s) under test — aliases {@link WebMvcTest#controllers()}. */
    @AliasFor(annotation = WebMvcTest.class, attribute = "controllers")
    Class<?>[] value() default {};
}
