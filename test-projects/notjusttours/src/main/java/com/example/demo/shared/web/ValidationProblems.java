package com.example.demo.shared.web;

import com.example.demo.shared.web.ApiProblem.Violation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

/**
 * Turns a bean-validation failure into the app's validation problem: {@code code = VALIDATION_FAILED}, every
 * violation grouped by input under a {@code fieldErrors} property, and a joined one-line {@code detail} so a
 * client that only shows a toast still has something to show.
 *
 * <p>The shape is the <strong>union</strong> of the two that existed before, so neither kind of client breaks:
 * {@code catalog}'s advice returned {@code {code, fieldErrors}} (all violations at once, per field) while
 * {@code transfers} and the ~10 admin controllers returned {@code {code, message}} with the violations joined
 * into one string. Both fields are now always present.
 */
final class ValidationProblems {

    static final String CODE = "VALIDATION_FAILED";

    /** Property name of the per-input violation map: input name → the violations on it. */
    static final String FIELD_ERRORS = "fieldErrors";

    private ValidationProblems() {
    }

    /** Violations on an {@code @Valid @RequestBody} argument, as reported by the binding result. */
    static ProblemDetail from(BindingResult result) {
        Map<String, List<Violation>> grouped = new LinkedHashMap<>();
        for (FieldError error : result.getFieldErrors()) {
            add(grouped, error.getField(), error);
        }
        // class-level / cross-field rules (@AssertTrue on the record) are not bound to a single property
        for (ObjectError error : result.getGlobalErrors()) {
            add(grouped, error.getObjectName(), error);
        }
        return problem(grouped);
    }

    /**
     * Violations on individual handler arguments — a {@code @Min} path variable, a {@code @NotBlank} request
     * parameter, an element of a validated collection. Spring reports these separately from body binding.
     */
    static ProblemDetail from(HandlerMethodValidationException exception) {
        Map<String, List<Violation>> grouped = new LinkedHashMap<>();
        for (ParameterValidationResult result : exception.getParameterValidationResults()) {
            if (result instanceof ParameterErrors errors) {
                for (FieldError error : errors.getFieldErrors()) {
                    add(grouped, error.getField(), error);
                }
                for (ObjectError error : errors.getGlobalErrors()) {
                    add(grouped, errors.getObjectName(), error);
                }
            } else {
                String input = nameOf(result.getMethodParameter());
                result.getResolvableErrors().forEach(error -> add(grouped, input, error));
            }
        }
        return problem(grouped);
    }

    private static ProblemDetail problem(Map<String, List<Violation>> grouped) {
        String summary = grouped.entrySet().stream()
                .flatMap(entry -> entry.getValue().stream().map(violation -> entry.getKey() + " " + violation.message()))
                .collect(Collectors.joining("; "));
        ProblemDetail problem = ApiProblem.of(HttpStatus.BAD_REQUEST, CODE, summary);
        problem.setProperty(FIELD_ERRORS, grouped);
        return problem;
    }

    private static void add(Map<String, List<Violation>> grouped, String input, MessageSourceResolvable error) {
        grouped.computeIfAbsent(input, key -> new ArrayList<>()).add(toViolation(error));
    }

    /**
     * The constraint's plain name as the code (e.g. {@code NotNull}, {@code Size}, {@code AssertTrue}) plus its
     * resolved message. Bean validation lists codes most-specific first ({@code NotNull.request.name} …
     * {@code NotNull}), so the last one is the constraint itself — the same value {@link ObjectError#getCode()}
     * returns, which is what the catalog advice used to publish.
     */
    private static Violation toViolation(MessageSourceResolvable error) {
        String[] codes = error.getCodes();
        String code = codes == null || codes.length == 0 ? "Invalid" : codes[codes.length - 1];
        String message = error.getDefaultMessage() == null ? "invalid" : error.getDefaultMessage();
        return new Violation(code, message);
    }

    private static String nameOf(MethodParameter parameter) {
        String name = parameter.getParameterName();
        return name != null ? name : "arg" + parameter.getParameterIndex();
    }
}
