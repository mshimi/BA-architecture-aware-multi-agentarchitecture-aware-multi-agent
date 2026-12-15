package com.example.demo.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.shared.web.ApiProblem.Violation;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.BindingResult;
import org.springframework.validation.DirectFieldBindingResult;

/**
 * Pins the validation problem body as the <em>union</em> of the two shapes it replaces: the grouped
 * {@code fieldErrors} map catalog's advice returned and the joined {@code message} string the transfers advice
 * and the admin controllers returned. A client reading either keeps working.
 */
class ValidationProblemsTest {

    private record CreateRequest(String name, Integer sortOrder) {
    }

    /** Field access, not bean properties: the target is a record, whose accessors are not getters. */
    private static BindingResult resultFor(CreateRequest target) {
        return new DirectFieldBindingResult(target, "createRequest");
    }

    @Test
    void groupsViolationsByFieldAndKeepsTheConstraintNameAsTheCode() {
        BindingResult result = resultFor(new CreateRequest(null, null));
        result.rejectValue("name", "NotBlank", "must not be blank");
        result.rejectValue("name", "Size", "size must be between 1 and 60");
        result.rejectValue("sortOrder", "NotNull", "must not be null");

        ProblemDetail problem = ValidationProblems.from(result);

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getProperties()).containsEntry(ApiProblem.CODE, "VALIDATION_FAILED");
        Map<String, List<Violation>> fieldErrors = fieldErrorsOf(problem);
        assertThat(fieldErrors).containsOnlyKeys("name", "sortOrder");
        assertThat(fieldErrors.get("name")).containsExactly(
                new Violation("NotBlank", "must not be blank"),
                new Violation("Size", "size must be between 1 and 60"));
        assertThat(fieldErrors.get("sortOrder")).containsExactly(new Violation("NotNull", "must not be null"));
    }

    @Test
    void joinsEveryViolationIntoTheMessageTheOlderClientsRead() {
        BindingResult result = resultFor(new CreateRequest(null, 3));
        result.rejectValue("name", "NotBlank", "must not be blank");
        result.rejectValue("sortOrder", "Max", "must be at most 2");

        ProblemDetail problem = ValidationProblems.from(result);

        assertThat(problem.getDetail()).isEqualTo("name must not be blank; sortOrder must be at most 2");
        assertThat(problem.getProperties()).containsEntry(ApiProblem.MESSAGE, problem.getDetail());
    }

    @Test
    void keepsCrossFieldRulesUnderTheObjectName() {
        BindingResult result = resultFor(new CreateRequest("Cadiz", 1));
        result.reject("AssertTrue", "either a city or a country is required");

        Map<String, List<Violation>> fieldErrors = fieldErrorsOf(ValidationProblems.from(result));

        assertThat(fieldErrors).containsOnlyKeys("createRequest");
        assertThat(fieldErrors.get("createRequest"))
                .containsExactly(new Violation("AssertTrue", "either a city or a country is required"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, List<Violation>> fieldErrorsOf(ProblemDetail problem) {
        return (Map<String, List<Violation>>) problem.getProperties().get(ValidationProblems.FIELD_ERRORS);
    }
}
