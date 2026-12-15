package com.example.demo.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * The app-wide error contract: every cross-cutting web failure becomes one {@link ApiProblem} body instead of a
 * per-module {@code ErrorResponse} record (or, where no module handled it, Spring Boot's whitebox
 * {@code /error} body). Handles what is not a module's own domain failure:
 *
 * <ul>
 *   <li>bean validation on a body ({@link MethodArgumentNotValidException}) or on individual arguments
 *       ({@link HandlerMethodValidationException}) → {@code 400 VALIDATION_FAILED};</li>
 *   <li>a path variable or request parameter that will not convert — a malformed {@code UUID}, an unknown enum
 *       constant → {@code 400 INVALID_INPUT} (was a whitebox 400 with no code);</li>
 *   <li>a missing required parameter → {@code 400 MISSING_PARAMETER}; an unparseable body →
 *       {@code 400 MALFORMED_REQUEST};</li>
 *   <li>{@link IllegalArgumentException} → {@code 400 INVALID_INPUT}, the handler ~15 admin controllers each
 *       declared for themselves and catalog never did — which is why an unknown {@code ?dur=}/{@code ?sort=}
 *       token on the public listing was a 500 (catalog web W2);</li>
 *   <li>anything else unmapped → {@code 500 INTERNAL_ERROR} with the cause logged and <em>not</em> disclosed.</li>
 * </ul>
 *
 * <p><strong>Ordering matters.</strong> This advice declares a catch-all, so it is pinned to
 * {@link Ordered#LOWEST_PRECEDENCE}: Spring picks the first <em>advice</em> that can handle an exception at all,
 * so an earlier catch-all would swallow exceptions a module advice maps more precisely. Module advices are
 * therefore pinned to {@link Ordered#HIGHEST_PRECEDENCE} — an unordered advice ties with this one and the
 * winner would be classpath-scan order. {@code ApiErrorAdviceOrderingTest} enforces both halves of that rule.
 */
@Order(Ordered.LOWEST_PRECEDENCE)
@RestControllerAdvice
class ApiErrorAdvice {

    private static final Logger log = LoggerFactory.getLogger(ApiErrorAdvice.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> onInvalidBody(MethodArgumentNotValidException exception) {
        return ApiProblem.response(ValidationProblems.from(exception.getBindingResult()));
    }

    /**
     * A repeat of a command that already succeeded under its Idempotency-Key — the earlier press did the
     * work (docs/features/idempotency-keys.md). A conflict about state, not a malformed request.
     */
    @ExceptionHandler(com.example.demo.shared.idempotency.IdempotencyClaims.DuplicateCommand.class)
    ResponseEntity<ProblemDetail> onDuplicateCommand(
            com.example.demo.shared.idempotency.IdempotencyClaims.DuplicateCommand exception) {
        return ApiProblem.response(org.springframework.http.HttpStatus.CONFLICT, "IDEMPOTENT_REPLAY",
                exception.getMessage());
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ProblemDetail> onInvalidArguments(HandlerMethodValidationException exception) {
        return ApiProblem.response(ValidationProblems.from(exception));
    }

    /** A value that would not convert to the declared parameter type; enums list what was expected. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ProblemDetail> onTypeMismatch(MethodArgumentTypeMismatchException exception) {
        Class<?> required = exception.getRequiredType();
        StringBuilder detail = new StringBuilder("'").append(exception.getName()).append("' is not a valid ")
                .append(required == null ? "value" : required.getSimpleName());
        if (required != null && required.isEnum()) {
            detail.append(" (expected one of: ");
            Object[] constants = required.getEnumConstants();
            for (int i = 0; i < constants.length; i++) {
                detail.append(i == 0 ? "" : ", ").append(constants[i]);
            }
            detail.append(')');
        }
        log.debug("rejecting parameter '{}'", exception.getName(), exception);
        return ApiProblem.response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", detail.toString());
    }

    /** A required parameter, header, cookie or path variable that is absent. */
    @ExceptionHandler(ServletRequestBindingException.class)
    ResponseEntity<ProblemDetail> onMissingValue(ServletRequestBindingException exception) {
        return ApiProblem.response(HttpStatus.BAD_REQUEST, "MISSING_PARAMETER", detailOf(exception));
    }

    /**
     * A body Jackson could not read. The parse failure is logged, not returned: its message names internal
     * types and reference chains ({@code Cannot deserialize value of type com.example…}).
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> onUnreadableBody(HttpMessageNotReadableException exception) {
        log.debug("unreadable request body", exception);
        return ApiProblem.response(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST",
                "The request body could not be read.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> onInvalidInput(IllegalArgumentException exception) {
        return ApiProblem.response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", exception.getMessage());
    }

    /**
     * Last resort. The two security exceptions are rethrown — the filter chain translates them into the
     * app's 401/403 bodies. Spring MVC's own failures ({@link ErrorResponse}s: a 404 for an unknown path,
     * a 405, an unsupported media type…) already carry the right status and a client-safe detail, but their
     * default rendering was the legacy whitebox shape — on API/management routes they are now
     * <em>decorated</em> with the machine-readable {@code code} + {@code message} pair and returned, so the
     * frontend sees exactly one error format (book audit tier 3 #2; this replaces flipping
     * {@code spring.mvc.problemdetails.enabled}, which could not have added {@code code}). Non-API routes
     * (server-rendered admin pages, static assets) keep the default handling via rethrow. Everything else
     * is an unmapped 500 with the cause logged and <em>not</em> disclosed.
     */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> onUnexpected(Exception exception, HttpServletRequest request) throws Exception {
        if (exception instanceof AccessDeniedException || exception instanceof AuthenticationException) {
            throw exception;
        }
        if (exception instanceof ErrorResponse framework) {
            String uri = request.getRequestURI();
            if (!uri.startsWith("/api/") && !uri.startsWith("/actuator/")) {
                throw exception;
            }
            ProblemDetail body = framework.getBody();
            HttpStatus status = HttpStatus.resolve(framework.getStatusCode().value());
            String detail = body.getDetail() != null ? body.getDetail()
                    : (status != null ? status.getReasonPhrase() : "Request failed");
            body.setDetail(detail);
            body.setProperty(ApiProblem.CODE, status != null ? status.name() : "ERROR");
            body.setProperty(ApiProblem.MESSAGE, detail);
            // Keep the framework's headers — a 405's Allow header is part of the contract.
            return ResponseEntity.status(framework.getStatusCode()).headers(framework.getHeaders()).body(body);
        }
        log.error("Unhandled exception while serving a request", exception);
        return ApiProblem.response(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "The request could not be completed.");
    }

    /** Spring's own detail for its binding failures — already client-safe, unlike {@code getMessage()}. */
    private static String detailOf(ErrorResponse exception) {
        return exception.getBody().getDetail();
    }
}
