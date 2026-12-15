package com.example.demo.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.OrderUtils;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Guards the one rule the shared error contract depends on and the compiler cannot check: Spring resolves an
 * exception through the <em>first advice that can handle it at all</em>, so {@link ApiErrorAdvice}'s catch-all
 * must sort last and every module advice must sort before it. Two advices without an explicit {@code @Order}
 * both sit at {@link Ordered#LOWEST_PRECEDENCE} and the winner is classpath-scan order — which would silently
 * turn a module's mapped 409 into a generic 500 on some machines and not others.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiErrorAdviceOrderingTest {

    @Autowired
    ApplicationContext context;

    @Test
    void theSharedCatchAllSortsLast() {
        assertThat(OrderUtils.getOrder(ApiErrorAdvice.class)).isEqualTo(Ordered.LOWEST_PRECEDENCE);
    }

    @Test
    void everyModuleAdviceDeclaresItsPrecedenceAheadOfTheCatchAll() {
        Map<String, Object> advices = context.getBeansWithAnnotation(RestControllerAdvice.class);
        assertThat(advices).as("no @RestControllerAdvice beans found — the scan is wrong, not the app").isNotEmpty();

        List<String> unpinned = new ArrayList<>();
        for (Object advice : advices.values()) {
            Class<?> type = ClassUtils.getUserClass(advice);
            if (type.equals(ApiErrorAdvice.class) || !handlesExceptions(type)) {
                continue;
            }
            // Third-party advices (e.g. springdoc's) handle only their own library's exception types and
            // cannot swallow a module failure — the precedence rule protects OUR advices only.
            if (!type.getPackageName().startsWith("com.example.demo")) {
                continue;
            }
            Integer order = OrderUtils.getOrder(type);
            if (order == null || order >= Ordered.LOWEST_PRECEDENCE) {
                unpinned.add(type.getName());
            }
        }

        assertThat(unpinned)
                .as("add @Order(Ordered.HIGHEST_PRECEDENCE) — an unordered advice ties with the shared catch-all")
                .isEmpty();
    }

    private static boolean handlesExceptions(Class<?> type) {
        for (Method method : type.getDeclaredMethods()) {
            if (method.isAnnotationPresent(ExceptionHandler.class)) {
                return true;
            }
        }
        return false;
    }
}
