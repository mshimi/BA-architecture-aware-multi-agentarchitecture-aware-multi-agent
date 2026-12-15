package com.example.demo.catalog.internal.domain.excursion.publication;

/**
 * A component of an excursion that can report its own publication-readiness. Implemented by the aggregate
 * ({@code Excursion}) and by the value objects that hold publishable state ({@code ExcursionContent},
 * {@code Media}, {@code TransferPolicy}, {@code ExcursionRefAssignments}).
 *
 * <p>Each implementation inspects only the state it owns and records every unmet {@link PublishRequirement} into
 * the supplied {@link PublishReadinessChecker}. Thresholds (e.g. the minimum number of gallery images) and the
 * required content language come from the checker, so the rules stay in one place while each component keeps its
 * own encapsulation.
 */
public interface PublishReadiness {

    /** Record into {@code checker} every {@link PublishRequirement} this component does not yet satisfy. */
    void checkReadiness(PublishReadinessChecker checker);
}
