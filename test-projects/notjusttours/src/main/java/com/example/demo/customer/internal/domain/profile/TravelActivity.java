package com.example.demo.customer.internal.domain.profile;

/**
 * The activities a customer can declare a proficiency in — the four {@link SkillLevel} fields of
 * {@link TravelPreferences}, named so they can be <em>iterated</em> instead of hand-written one by one.
 *
 * <p>{@link TravelPreferences} stores them as four parallel columns, which is right for a table and wrong for
 * everything else. Every read surface that wanted "what does this guest actually do" had to spell out all four
 * accessors and then filter the {@link SkillLevel#NONE}s back out, and every filter that wanted "find me the
 * advanced divers" had to pick a column by hand. This enum turns both into a loop, and adding a fifth activity
 * into one new constant rather than a change at every call site.
 *
 * <p>Named for the activity as a customer would say it ({@code DIVING}), not for the column ({@code diveLevel}).
 */
public enum TravelActivity {

    DIVING("Diving"),
    KITESURFING("Kitesurfing"),
    SURFING("Surfing"),
    FREEDIVING("Freediving");

    private final String displayName;

    TravelActivity(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /**
     * This activity's level in {@code preferences}. Never null — a profile with no travel block at all reads as
     * {@link SkillLevel#NONE}, the same answer as one that has the block and declared nothing.
     */
    public SkillLevel levelIn(TravelPreferences preferences) {
        if (preferences == null) {
            return SkillLevel.NONE;
        }
        SkillLevel level = switch (this) {
            case DIVING -> preferences.diveLevel();
            case KITESURFING -> preferences.kitesurfLevel();
            case SURFING -> preferences.surfLevel();
            case FREEDIVING -> preferences.freedivingLevel();
        };
        return level == null ? SkillLevel.NONE : level;
    }

    /** Whether the customer said anything at all about this activity. */
    public boolean declaredIn(TravelPreferences preferences) {
        return levelIn(preferences) != SkillLevel.NONE;
    }
}
