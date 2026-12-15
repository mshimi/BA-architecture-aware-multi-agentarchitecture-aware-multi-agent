package com.example.demo.media.internal.web;

import com.example.demo.media.internal.application.MediaContentResolver;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Error mapping for the media module's controllers, in one place.
 *
 * <p>Replaces the identical {@code @ExceptionHandler} pairs that had been copied into each of the three controllers.
 * Scoped by package so it cannot affect any other module's error contract, and ordered ahead of the shared catch-all
 * so these mappings win rather than tying with it on classpath-scan order.
 */
@RestControllerAdvice(basePackageClasses = MediaWebAdvice.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class MediaWebAdvice {

    /**
     * Deliberately indistinguishable from "you may not see this": an unknown id and someone else's id must answer
     * the same way, or the endpoint becomes an existence oracle for media ids.
     */
    @ExceptionHandler(MediaContentResolver.NotFound.class)
    ResponseEntity<ProblemDetail> onNotFound() {
        return ApiProblem.response(HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "No such media object.");
    }

    @ExceptionHandler(MediaContentResolver.AccessDenied.class)
    ResponseEntity<ProblemDetail> onAccessDenied() {
        return ApiProblem.response(HttpStatus.FORBIDDEN, "MEDIA_ACCESS_DENIED", "Not visible to this caller.");
    }

    /**
     * Upload validation — an unsupported mime, an over-cap file, or an image the decoder rejects. The message is the
     * domain's own sentence and is safe to return: it says what was wrong with the file the caller just sent.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> onInvalidUpload(IllegalArgumentException e) {
        return ApiProblem.response(HttpStatus.BAD_REQUEST, "MEDIA_INVALID", e.getMessage());
    }
}
