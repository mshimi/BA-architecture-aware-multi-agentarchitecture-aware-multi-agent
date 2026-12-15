package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.domain.excursion.publication.ReadinessReport;
import java.util.List;

/**
 * The web shape of a {@link ReadinessReport}: whether the excursion is {@code ready} to publish and, if not, what
 * to fix — the unmet structural {@code missing} requirements plus any {@code invalidReferences} (supplier / city /
 * transfer areas / classification that no longer exist or are inactive). Each requirement carries its stable
 * {@code code} (for client-side localization / deep-linking), the {@code section} of the admin UI that fixes it,
 * and a default English {@code message}; reference issues are plain messages.
 */
public record PublishReadinessResponse(boolean ready, List<Requirement> missing, List<String> invalidReferences) {

    public record Requirement(String code, String section, String message) {
    }

    public static PublishReadinessResponse from(ReadinessReport report) {
        List<Requirement> missing = report.missing().stream()
                .map(r -> new Requirement(r.code(), r.section().name(), r.message()))
                .toList();
        return new PublishReadinessResponse(report.ready(), missing, report.invalidReferences());
    }
}
