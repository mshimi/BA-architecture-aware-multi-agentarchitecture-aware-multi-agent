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
 * The UI's "edit schedule", honouring immutability: retire the ACTIVE target and open the corrected schedule in
 * one transaction (see {@link ReplacePriceRuleUseCase} for the contract's rationale). Returns the new id.
 */
@UseCase
public class ReplaceScheduleUseCase extends CommercialsUseCase<ReplaceScheduleUseCase.Command, UUID> {

    public ReplaceScheduleUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId, UUID scheduleId, ScheduleInput input) {
    }

    @Override
    @Transactional
    public Result<UUID, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            UUID newScheduleId = commercials.replaceSchedule(command.scheduleId(), command.input());
            save(commercials);
            return Result.success(newScheduleId);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
