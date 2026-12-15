package com.example.demo.customer.internal.domain.profile;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * A customer's self-declared activity proficiencies and free-text needs, surfaced on the profile and used to
 * match suitable excursions. A value object owned by {@link CustomerProfile}. Ported from the source's
 * {@code TravelPreferences}, with typed {@link SkillLevel}s instead of free-text.
 */
@Embeddable
public record TravelPreferences(

        @Enumerated(EnumType.STRING)
        @Column(name = "dive_level")
        SkillLevel diveLevel,

        @Enumerated(EnumType.STRING)
        @Column(name = "kitesurf_level")
        SkillLevel kitesurfLevel,

        @Enumerated(EnumType.STRING)
        @Column(name = "surf_level")
        SkillLevel surfLevel,

        @Enumerated(EnumType.STRING)
        @Column(name = "freediving_level")
        SkillLevel freedivingLevel,

        @Column(name = "dietary_notes", length = 1000)
        String dietaryNotes,

        @Column(name = "accessibility_notes", length = 1000)
        String accessibilityNotes) {

    public TravelPreferences {
        diveLevel = diveLevel == null ? SkillLevel.NONE : diveLevel;
        kitesurfLevel = kitesurfLevel == null ? SkillLevel.NONE : kitesurfLevel;
        surfLevel = surfLevel == null ? SkillLevel.NONE : surfLevel;
        freedivingLevel = freedivingLevel == null ? SkillLevel.NONE : freedivingLevel;
        dietaryNotes = blankToNull(dietaryNotes);
        accessibilityNotes = blankToNull(accessibilityNotes);
    }

    /** Nothing declared yet. */
    public static TravelPreferences empty() {
        return new TravelPreferences(SkillLevel.NONE, SkillLevel.NONE, SkillLevel.NONE, SkillLevel.NONE, null, null);
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
