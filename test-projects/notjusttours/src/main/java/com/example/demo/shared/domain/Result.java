package com.example.demo.shared.domain;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A functional Result type that encapsulates either a successful value (S) or an error (E).
 */
public sealed interface Result<S, E> {

    // --- Factory Methods ---

    static <S, E> Result<S, E> success(S value) {
        return new Success<>(value);
    }

    static <S, E> Result<S, E> failure(E error) {
        return new Failure<>(error);
    }

    // --- The Sealed States ---

    record Success<S, E>(S value) implements Result<S, E> {}
    record Failure<S, E>(E error) implements Result<S, E> {}

    // --- Core Functional Operations ---

    /**
     * Transforms the result using pattern matching. (Similar to Rust's match).
     */
    default <T> T fold(Function<? super S, ? extends T> onSuccess,
                       Function<? super E, ? extends T> onFailure) {
        return switch (this) {
            case Success<S, E> s -> onSuccess.apply(s.value());
            case Failure<S, E> f -> onFailure.apply(f.error());
        };
    }

    /**
     * Transforms the success value if present, keeping the error intact if not.
     */
    default <U> Result<U, E> map(Function<? super S, ? extends U> mapper) {
        return switch (this) {
            case Success<S, E> s -> Result.success(mapper.apply(s.value()));
            case Failure<S, E> f -> Result.failure(f.error());
        };
    }

    /**
     * Chains another Result-returning operation if this one is successful.
     */
    default <U> Result<U, E> flatMap(Function<? super S, ? extends Result<U, E>> mapper) {
        return switch (this) {
            case Success<S, E> s -> mapper.apply(s.value());
            case Failure<S, E> f -> Result.failure(f.error());
        };
    }

    // --- Utility Methods ---

    default boolean isSuccess() {
        return this instanceof Success<S, E>;
    }

    default boolean isFailure() {
        return this instanceof Failure<S, E>;
    }

    default Optional<S> getSuccess() {
        return this instanceof Success<S, E>(S value) ? Optional.of(value) : Optional.empty();
    }

    default void ifSuccess(Consumer<? super S> consumer) {
        if (this instanceof Success<S, E>(S value)) {
            consumer.accept(value);
        }
    }
}