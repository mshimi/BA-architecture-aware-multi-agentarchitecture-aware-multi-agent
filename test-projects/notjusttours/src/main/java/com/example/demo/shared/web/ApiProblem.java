package com.example.demo.shared.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

/**
 * The one error body every API endpoint returns: an RFC 9457 {@link ProblemDetail} carrying the failing
 * module's machine-readable {@code code}. Replaces the ~25 structurally identical {@code ErrorResponse(code,
 * message)} records that used to be declared once per advice and once per controller.
 *
 * <p>The serialized shape is
 * <pre>{@code {"type":"about:blank","title":"Conflict","status":409,"detail":"…","code":"SlugAlreadyExists","message":"…"}}</pre>
 *
 * <p>Two deliberate deviations from a textbook {@code ProblemDetail}, both to keep this a strictly additive
 * change for the Next.js storefront/admin (which read {@code code} and {@code message}):
 * <ul>
 *   <li><strong>{@code code} is the machine-readable key</strong>, not {@code type}. Every module already
 *       returns a {@code code} and the frontend switches on it; {@code type} stays {@code about:blank}
 *       rather than minting a URI vocabulary nobody consumes.</li>
 *   <li><strong>{@code message} mirrors {@code detail}</strong> under the field name the frontend reads today.
 *       Transitional duplication — {@code detail} is the RFC field, {@code message} is the one already in use.</li>
 * </ul>
 *
 * <p>The response media type stays {@code application/json} rather than {@code application/problem+json}: a
 * client testing {@code content-type.includes("application/json")} would stop recognising its own error bodies,
 * and that breakage would buy nothing the {@code status} field does not already carry.
 *
 * <p>Module advices map their own failures to a status and pass the code through — see
 * {@code catalog}'s {@code ExcursionExceptionAdvice} for the canonical shape. Cross-cutting framework failures
 * (bean validation, binding, unreadable bodies, anything unmapped) are handled once in {@link ApiErrorAdvice}.
 */
public final class ApiProblem {

    /** Property name of the machine-readable failure code (e.g. {@code ExcursionNotFound}, {@code INVALID_INPUT}). */
    public static final String CODE = "code";

    /** Property name mirroring {@link ProblemDetail#getDetail()} under the field name the frontend reads. */
    public static final String MESSAGE = "message";

    private ApiProblem() {
    }

    /** A problem for {@code status} with an explicit {@code code}; a blank message falls back to the status reason. */
    public static ProblemDetail of(HttpStatusCode status, String code, String message) {
        String detail = message == null || message.isBlank() ? reason(status) : message;
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(reason(status));
        problem.setDetail(detail);
        problem.setProperty(CODE, code);
        problem.setProperty(MESSAGE, detail);
        return problem;
    }

    /**
     * A problem for a thrown domain failure: the exception's simple name becomes the {@code code} and its
     * message the {@code detail} — the convention every module advice already followed by hand.
     */
    public static ProblemDetail of(HttpStatusCode status, Throwable failure) {
        return of(status, failure.getClass().getSimpleName(), failure.getMessage());
    }

    /** Wraps a problem (possibly carrying extra properties) in a response with the problem's own status. */
    public static ResponseEntity<ProblemDetail> response(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    /** Shorthand for {@link #response(ProblemDetail)} over {@link #of(HttpStatusCode, String, String)}. */
    public static ResponseEntity<ProblemDetail> response(HttpStatusCode status, String code, String message) {
        return response(of(status, code, message));
    }

    /** Shorthand for {@link #response(ProblemDetail)} over {@link #of(HttpStatusCode, Throwable)}. */
    public static ResponseEntity<ProblemDetail> response(HttpStatusCode status, Throwable failure) {
        return response(of(status, failure));
    }

    /** One constraint violation on one input: the constraint's name as {@code code} plus its resolved message. */
    public record Violation(String code, String message) {
    }

    private static String reason(HttpStatusCode status) {
        HttpStatus resolved = HttpStatus.resolve(status.value());
        return resolved != null ? resolved.getReasonPhrase() : "Error";
    }
}
