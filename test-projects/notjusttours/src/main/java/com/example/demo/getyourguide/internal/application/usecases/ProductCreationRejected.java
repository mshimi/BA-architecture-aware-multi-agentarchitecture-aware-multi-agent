package com.example.demo.getyourguide.internal.application.usecases;

import java.util.List;

/** Internal command abort; throwing it ensures source validation failures roll back claimed commands. */
public final class ProductCreationRejected extends RuntimeException {
    private final UseCaseContract.Failure failure;
    public ProductCreationRejected(UseCaseContract.FailureKind kind, String field, String message) {
        super(message);
        failure = new UseCaseContract.Failure(kind, message,
                List.of(new UseCaseContract.Issue(kind.name(), field, message)));
    }
    /** A readiness or eligibility verdict with its complete issue list. */
    public ProductCreationRejected(UseCaseContract.Failure failure) {
        super(failure.message());
        this.failure = failure;
    }
    public UseCaseContract.Failure failure() { return failure; }
}
