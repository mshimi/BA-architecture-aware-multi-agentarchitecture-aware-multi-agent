package com.example.demo.catalog.internal.application;

import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishRequirement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * The commercial half of publish readiness: an excursion may only go live with at least one active schedule and
 * one active price rule <em>of its own type's shape</em>. Without this gate a publish "succeeded" and then the
 * excursion silently never got a live storefront row — it resolved to NoActivePrice forever and nobody was told.
 * Application-side (like {@link ExcursionReferenceValidator}) because the commercials live in their own
 * repositories, invisible to the {@code Excursion} aggregate's structural checklist.
 */
@Component
@EnableConfigurationProperties(CatalogPublicationProperties.class)
public class CommercialPublicationValidator {

    private final ExcursionCommercialsRepository commercials;

    CommercialPublicationValidator(ExcursionCommercialsRepository commercials) {
        this.commercials = commercials;
    }

    /** The commercial requirements the excursion still misses (empty = commercially ready to sell). */
    public List<PublishRequirement> findMissingCommercials(UUID excursionId) {
        // Fresh assembly (ForEdit) — a readiness verdict must not be computed off a stale cached aggregate.
        ExcursionCommercials aggregate = commercials.findByIdForEdit(excursionId).orElse(null);
        if (aggregate == null) {
            return List.of(PublishRequirement.ACTIVE_SCHEDULE, PublishRequirement.ACTIVE_PRICE_RULE);
        }
        List<PublishRequirement> missing = new ArrayList<>();
        boolean hasActiveSchedule = aggregate.schedules().stream().anyMatch(s -> s.isActive());
        boolean hasMatchingActiveRule = aggregate.priceRules().stream()
                .anyMatch(rule -> rule.isActive() && rule.matchesType(aggregate.type()));
        if (!hasActiveSchedule) {
            missing.add(PublishRequirement.ACTIVE_SCHEDULE);
        }
        if (!hasMatchingActiveRule) {
            missing.add(PublishRequirement.ACTIVE_PRICE_RULE);
        }
        return missing;
    }
}
