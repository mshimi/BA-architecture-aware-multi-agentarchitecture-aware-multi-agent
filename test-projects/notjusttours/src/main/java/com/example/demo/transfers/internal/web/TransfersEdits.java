package com.example.demo.transfers.internal.web;

import com.example.demo.shared.domain.Result;
import com.example.demo.transfers.TransfersException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Shared helper for the transfers write controllers (admin &amp; supplier live in sibling sub-packages): the
 * {@code Result → 201/204} mappers. A failure re-throws its domain exception for {@link TransfersExceptionAdvice}
 * to map onto a status. {@code public} so the audience sub-packages can call it; request-body → domain
 * conversions live with each audience's own inputs (e.g. {@code admin.inputs.AdminTransferInputs}).
 */
public final class TransfersEdits {

    private TransfersEdits() {
    }

    /** 204 on success; on failure re-throw the domain exception for the advice to map. */
    public static ResponseEntity<Void> noContent(Result<Void, TransfersException> result) {
        return switch (result) {
            case Result.Success<Void, TransfersException> ignored -> ResponseEntity.noContent().build();
            case Result.Failure<Void, TransfersException> failure -> throw failure.error();
        };
    }

    /** 201 on success; on failure re-throw the domain exception for the advice to map. */
    public static ResponseEntity<Void> created(Result<Void, TransfersException> result) {
        return switch (result) {
            case Result.Success<Void, TransfersException> ignored -> ResponseEntity.status(HttpStatus.CREATED).build();
            case Result.Failure<Void, TransfersException> failure -> throw failure.error();
        };
    }
}
