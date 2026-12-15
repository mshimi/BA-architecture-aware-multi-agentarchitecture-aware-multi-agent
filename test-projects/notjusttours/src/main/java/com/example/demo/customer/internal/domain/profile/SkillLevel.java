package com.example.demo.customer.internal.domain.profile;

/**
 * A customer's self-declared proficiency for an activity (diving, kitesurfing, surfing, freediving). Used to
 * match guests to suitable excursions. Typed enum — an improvement over the source's free-text levels.
 */
public enum SkillLevel {

    NONE("Not set"),
    BEGINNER("Beginner"),
    INTERMEDIATE("Intermediate"),
    ADVANCED("Advanced"),
    EXPERT("Expert");

    private final String displayName;

    SkillLevel(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
