package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Comparator;
import java.util.List;

/**
 * Children-pricing policy payload — the {@code usage} role it fills plus its age bands. {@code name} is
 * optional (a default is applied when absent); {@code bands} are required. Each band's {@code sortOrder}
 * is derived by the domain, never supplied here.
 */
public class ChildrenPolicy {

    /** Display name (optional). */
    @Size(max = 150, message = "childrenPolicy.name must not exceed 150 characters")
    public String name;

    /** Which role this policy prices for. */
    @NotNull(message = "childrenPolicy.usage is required")
    public ChildrenPolicyUsage usage;

    /** Age bands — required (at least one) whenever a children policy is supplied. */
    @NotEmpty(message = "childrenPolicy.bands must not be empty")
    @Valid
    public List<ChildAgeBandInput> bands;

    /**
     * The age bands within this policy must not overlap. Bands missing a bound are ignored here (their own
     * {@code @NotNull} / {@link ChildAgeBandInput#isAgeRangeValid} report those); the rest are checked in
     * ascending {@code ageFrom} order — the next band must start strictly after the previous band's
     * {@code ageTo}.
     */
    @AssertTrue(message = "childrenPolicy.bands must not overlap")
    private boolean isBandsNonOverlapping() {
        if (bands == null) {
            return true;
        }
        List<ChildAgeBandInput> ordered = bands.stream()
                .filter(band -> band != null && band.ageFrom != null && band.ageTo != null)
                .sorted(Comparator.comparingInt(band -> band.ageFrom))
                .toList();
        int prevTo = Integer.MIN_VALUE;
        for (ChildAgeBandInput band : ordered) {
            if (band.ageFrom <= prevTo) {
                return false;
            }
            prevTo = band.ageTo;
        }
        return true;
    }
}