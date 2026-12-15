package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.shared.DateRange;
import com.example.demo.shared.domain.Result;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Schedule section of UC-04. Inherit all source departures or filter them by one or more
 * source start times and inclusive date windows. Never creates source occurrences or claims
 * readiness/availability. Other configuration sections, wording and option identities survive.
 * Limited to an unlinked draft child of a draft product. Uses owner version and retry journal;
 * actual changes increment configuration revision and audit, identical saves are no-ops.
 */
public interface ConfigureOptionScheduleUseCase {
    Result<ProductView, Failure> execute(Command command);
    record Command(AdminContext context, UUID productId, UUID optionId, long expectedVersion, Input schedule) {}
    enum Mode { INHERIT_SOURCE, RESTRICT_SOURCE }
    record Input(Mode mode, List<LocalTime> startTimes, List<DateRange> dateRanges) {}
}
