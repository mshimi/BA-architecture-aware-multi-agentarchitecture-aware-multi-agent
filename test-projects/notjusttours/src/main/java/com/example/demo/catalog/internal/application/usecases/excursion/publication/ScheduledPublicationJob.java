package com.example.demo.catalog.internal.application.usecases.excursion.publication;

import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.shared.cron.CronJob;
import com.example.demo.shared.domain.Result;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Fires due scheduled publications: every minute (the {@code publish-due-excursions} Cloud Scheduler cron),
 * each excursion whose {@code publishAt} has passed goes through the same fully-gated
 * {@link PublishExcursionUseCase} an admin click uses — readiness, references and commercials are all checked
 * at fire time. A publish that fails its gates logs at ERROR and the schedule is cleared: silently retrying
 * every minute would spam nothing useful, and the admin must fix the checklist and reschedule deliberately. A
 * successful publish clears {@code publishAt} inside the aggregate.
 */
@Component
class ScheduledPublicationJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(ScheduledPublicationJob.class);
    private static final String SCHEDULER_ACTOR = "scheduler";

    private final ExcursionRepository excursions;
    private final PublishExcursionUseCase publish;
    private final SchedulePublicationUseCase schedule;
    private final java.time.Clock clock;

    ScheduledPublicationJob(ExcursionRepository excursions, PublishExcursionUseCase publish,
            SchedulePublicationUseCase schedule, java.time.Clock clock) {
        this.excursions = excursions;
        this.publish = publish;
        this.schedule = schedule;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "publish-due-excursions";
    }

    @Override
    public void run() {
        List<UUID> due = excursions.findIdsDueForScheduledPublish(clock.instant());
        for (UUID excursionId : due) {
            Result<Void, ?> result = publish.execute(
                    new PublishExcursionUseCase.Command(excursionId, SCHEDULER_ACTOR));
            if (result instanceof Result.Failure<Void, ?> failure) {
                log.error("Scheduled publish of excursion {} failed its gates — clearing the schedule; "
                        + "fix the checklist and reschedule: {}", excursionId, failure.error());
                schedule.execute(new SchedulePublicationUseCase.Command(excursionId, null));
            } else {
                log.info("Scheduled publish fired: excursion {} is live", excursionId);
            }
        }
    }
}
