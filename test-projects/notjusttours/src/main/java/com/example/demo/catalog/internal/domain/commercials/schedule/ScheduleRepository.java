package com.example.demo.catalog.internal.domain.commercials.schedule;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository port for {@link Schedule} — a standalone entity persisted on its own (the non-persistent
 * {@code ExcursionCommercials} aggregate is assembled from its schedules on demand). Implemented by an
 * infrastructure adapter.
 */
public interface ScheduleRepository {

    Schedule save(Schedule schedule);

    Optional<Schedule> findById(UUID id);

    /** All schedules for an excursion — active and closed — for the commercials aggregate / schedules tab. */
    List<Schedule> findByExcursionId(UUID excursionId);
}
