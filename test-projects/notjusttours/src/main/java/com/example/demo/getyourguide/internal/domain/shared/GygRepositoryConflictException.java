package com.example.demo.getyourguide.internal.domain.shared;

/** A stale write or duplicate persisted identity; no partial aggregate save may survive this failure. */
public class GygRepositoryConflictException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    public GygRepositoryConflictException(String message) {
        super(message);
    }
    public GygRepositoryConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}

