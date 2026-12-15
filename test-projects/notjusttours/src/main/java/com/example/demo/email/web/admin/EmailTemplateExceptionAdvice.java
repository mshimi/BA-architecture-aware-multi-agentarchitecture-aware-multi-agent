package com.example.demo.email.web.admin;

import com.example.demo.email.application.SaveEmailTemplateUseCase.InvalidEmailTemplate;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps the template rules to HTTP — the house advice pattern, scoped to this package. A well-formed request
 * the rules refuse is a 422 carrying the rule's own sentence, so the editor can show which placeholder it does
 * not know rather than "that didn't save".
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.email.web.admin")
class EmailTemplateExceptionAdvice {

    @ExceptionHandler(InvalidEmailTemplate.class)
    ResponseEntity<ProblemDetail> onInvalid(InvalidEmailTemplate ex) {
        return ApiProblem.response(HttpStatus.UNPROCESSABLE_ENTITY, ex);
    }
}
