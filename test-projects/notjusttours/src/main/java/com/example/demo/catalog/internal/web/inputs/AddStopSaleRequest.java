package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * Body for adding a stop-sale: a non-blank {@code reason} and at least one {@link PeriodRequest}. Each period is an
 * inclusive date range with its own start-time slots ({@code startTimes} empty = the whole of each day).
 *
 * <p>Friendly first-pass validation: a required, length-bounded reason, at least one period, and — per period —
 * both date bounds present, a range whose end is not before its start, and start times in {@code HH:mm} on a
 * 5-minute step. The domain ({@code StopSale.create} / {@code Period.of}) still enforces the full invariants. A
 * class (not a record), and its nested {@link PeriodRequest} likewise, so each can carry the {@code @AssertTrue}
 * cross-field check; deserialized and accessed exactly like the records they replaced.
 */
public class AddStopSaleRequest {

    @NotEmpty(message = "at least one period is required")
    private final List<@Valid PeriodRequest> periods;

    @NotBlank(message = "a stop-sale reason is required")
    @Size(max = 255, message = "a stop-sale reason must be at most 255 characters")
    private final String reason;

    public AddStopSaleRequest(List<PeriodRequest> periods, String reason) {
        this.periods = periods;
        this.reason = reason;
    }

    public List<PeriodRequest> periods() {
        return periods;
    }

    public String reason() {
        return reason;
    }

    /** One closed span: an inclusive {@code from}..{@code to} date range and the start times to shut within it. */
    public static class PeriodRequest {

        @NotNull(message = "a period start date is required")
        private final LocalDate from;

        @NotNull(message = "a period end date is required")
        private final LocalDate to;

        private final List<@Pattern(regexp = "^([01][0-9]|2[0-3]):[0-5][05]$",
                message = "each start time must be HH:mm with minutes in 5-minute steps (00, 05, ..., 55)") String> startTimes;

        public PeriodRequest(LocalDate from, LocalDate to, List<String> startTimes) {
            this.from = from;
            this.to = to;
            this.startTimes = startTimes;
        }

        public LocalDate from() {
            return from;
        }

        public LocalDate to() {
            return to;
        }

        public List<String> startTimes() {
            return startTimes;
        }

        /** The period end must not fall before its start. */
        @AssertTrue(message = "a period's end date (to) must not be before its start date (from)")
        public boolean isRangeValid() {
            return from == null || to == null || !to.isBefore(from);
        }
    }
}
