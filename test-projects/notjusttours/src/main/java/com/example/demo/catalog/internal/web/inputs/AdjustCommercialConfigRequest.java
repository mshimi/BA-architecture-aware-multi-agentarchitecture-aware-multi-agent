package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

/**
 * Body for setting an excursion's commercial config: the {@code conflict} strategy (which price rule wins), the
 * {@code offer} strategy (how offers combine), and the showcase "from" price settings — {@code referencePax} (the
 * group size a group-priced excursion is quoted for) and {@code rateWindowDays} (the rolling window it is scanned
 * over). Any field may be omitted — a {@code null} falls back to its default, so the resulting config is always
 * usable.
 *
 * <p>Validation only guards the numeric fields <em>when supplied</em>: a null is allowed (it means "use the
 * default"), but a provided {@code referencePax} / {@code rateWindowDays} must be positive and within a sane bound
 * (0 or negative would otherwise be silently coerced to the default, which hides a client mistake). A class (not a
 * record) for consistency with the other commercials requests; deserialized and accessed exactly like the record it
 * replaced.
 */
public class AdjustCommercialConfigRequest {

    private final ConflictStrategy conflict;

    private final OfferStrategy offer;

    @Positive(message = "referencePax must be at least 1")
    @Max(value = 100, message = "referencePax must not exceed 100")
    private final Integer referencePax;

    @Positive(message = "rateWindowDays must be at least 1")
    @Max(value = 365, message = "rateWindowDays must not exceed 365")
    private final Integer rateWindowDays;

    public AdjustCommercialConfigRequest(ConflictStrategy conflict, OfferStrategy offer, Integer referencePax,
            Integer rateWindowDays) {
        this.conflict = conflict;
        this.offer = offer;
        this.referencePax = referencePax;
        this.rateWindowDays = rateWindowDays;
    }

    public ConflictStrategy conflict() {
        return conflict;
    }

    public OfferStrategy offer() {
        return offer;
    }

    public Integer referencePax() {
        return referencePax;
    }

    public Integer rateWindowDays() {
        return rateWindowDays;
    }
}
