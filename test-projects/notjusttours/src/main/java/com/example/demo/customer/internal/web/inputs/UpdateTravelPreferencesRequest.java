package com.example.demo.customer.internal.web.inputs;

import com.example.demo.customer.internal.domain.profile.SkillLevel;
import com.example.demo.customer.internal.domain.profile.TravelPreferences;
import jakarta.validation.constraints.Size;

/**
 * Body for {@code PATCH /api/customer/profile/travel} — what the customer does and what a supplier must know
 * before taking them out.
 *
 * <p><strong>Replaces the whole block.</strong> An omitted skill level means {@code NONE} (not declared) and
 * an omitted note clears it.
 *
 * <p>The notes are capped at the column width rather than left unbounded: they are copied onto manifests a
 * supplier reads, and something longer than a paragraph there is a story nobody will read in time to act on
 * it. An unbounded field would also be a free write-amplification target on a customer-reachable endpoint.
 */
public record UpdateTravelPreferencesRequest(

        SkillLevel diveLevel,
        SkillLevel kitesurfLevel,
        SkillLevel surfLevel,
        SkillLevel freedivingLevel,

        /** Allergies, halal, vegetarian — what the caterer or boat needs. */
        @Size(max = 1000, message = "dietaryNotes must not exceed 1000 characters")
        String dietaryNotes,

        /** Mobility or assistance needs the supplier has to plan for. */
        @Size(max = 1000, message = "accessibilityNotes must not exceed 1000 characters")
        String accessibilityNotes) {

    /** The domain value object; an omitted level reads as {@code NONE}, an omitted note as absent. */
    public TravelPreferences toPreferences() {
        return new TravelPreferences(diveLevel, kitesurfLevel, surfLevel, freedivingLevel,
                dietaryNotes, accessibilityNotes);
    }
}
