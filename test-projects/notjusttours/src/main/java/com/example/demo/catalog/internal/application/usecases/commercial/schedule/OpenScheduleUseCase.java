package com.example.demo.catalog.internal.application.usecases.commercial.schedule;

import com.example.demo.catalog.internal.application.usecases.commercial.CommercialsUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleInput;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opens (registers) a new schedule for an excursion from validated {@link ScheduleInput}, returning the new
 * schedule's id. The input's invariants are enforced by the domain ({@code Schedule.create}); anything invalid
 * surfaces as {@link CommercialsException.InvalidSchedule}.
 */
@UseCase
public class OpenScheduleUseCase extends CommercialsUseCase<OpenScheduleUseCase.Command, UUID> {

    public OpenScheduleUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId, ScheduleInput input) {
    }

    @Override
    @Transactional
    public Result<UUID, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            UUID scheduleId = commercials.openSchedule(command.input());
            save(commercials);
            return Result.success(scheduleId);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
