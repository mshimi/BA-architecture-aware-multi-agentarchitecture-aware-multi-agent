package com.example.demo.catalog.internal.application.usecases.commercial.schedule;

import com.example.demo.catalog.internal.application.usecases.commercial.CommercialsUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Closes (retires) an excursion's schedule by id — kept for history, its seats drop out of the allotment. A
 * no-op if the schedule is already closed; {@link CommercialsException.ScheduleNotFound} if no schedule with that
 * id is attached to the excursion.
 */
@UseCase
public class CloseScheduleUseCase extends CommercialsUseCase<CloseScheduleUseCase.Command, Void> {

    public CloseScheduleUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId, UUID scheduleId) {
    }

    @Override
    @Transactional
    public Result<Void, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            commercials.closeSchedule(command.scheduleId());
            save(commercials);
            return Result.success(null);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
