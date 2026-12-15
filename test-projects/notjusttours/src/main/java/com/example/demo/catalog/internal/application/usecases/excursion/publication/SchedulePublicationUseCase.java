package com.example.demo.catalog.internal.application.usecases.excursion.publication;

import com.example.demo.catalog.internal.application.usecases.excursion.ExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.time.Instant;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sets or clears an excursion's scheduled go-live ({@code publishAt}). Scheduling does <em>not</em> pre-approve
 * anything: the {@link ScheduledPublicationJob} runs the same fully-gated publish an admin click would, at fire
 * time — so content, references and commercials are checked against the state of that moment, not this one.
 * Admin-only. A null {@code publishAt} clears a pending schedule.
 */
@UseCase
public class SchedulePublicationUseCase extends ExcursionUseCase<SchedulePublicationUseCase.Command, Void> {

    public SchedulePublicationUseCase(ExcursionRepository repo) {
        super(repo);
    }

    /** @param publishAt the future go-live moment, or {@code null} to cancel a pending one. */
    public record Command(UUID excursionId, Instant publishAt) {
    }

    @Override
    @Transactional
    public Result<Void, ExcursionException> execute(Command command) {
        return attempt(() -> {
            Excursion excursion = getById(command.excursionId());
            if (command.publishAt() == null) {
                excursion.clearScheduledPublication();
            } else {
                excursion.schedulePublication(command.publishAt());
            }
            save(excursion);
            return Result.success(null);
        });
    }

    /**
     * The pending go-live moment, or {@code null} when none is scheduled (read for the admin UI). A plain read
     * needs none of {@link #attempt}'s rollback machinery — an unknown excursion is the only failure.
     */
    @Transactional(readOnly = true)
    public Result<Instant, ExcursionException> scheduled(UUID excursionId) {
        try {
            return Result.success(getById(excursionId).publishAt());
        } catch (ExcursionException failure) {
            return Result.failure(failure);
        }
    }
}
