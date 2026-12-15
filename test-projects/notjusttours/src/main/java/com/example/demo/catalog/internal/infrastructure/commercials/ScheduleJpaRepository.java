package com.example.demo.catalog.internal.infrastructure.commercials;

import com.example.demo.catalog.internal.domain.commercials.schedule.Schedule;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data repository for {@link Schedule}. Package-private — used only by the adapter. */
interface ScheduleJpaRepository extends JpaRepository<Schedule, UUID> {

    List<Schedule> findByExcursionIdOrderByCreatedAtDesc(UUID excursionId);

    /**
     * The excursion's schedules usable for the calendar as of {@code today}: still active (not deactivated) and
     * whose season has not already ended (an open — {@code null} — season end never expires). Filtered in the
     * query so spent / retired schedules never leave the database. Newest first.
     */
    @Query("""
            select s from Schedule s
            where s.excursionId = :excursionId
              and s.status = com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleStatus.ACTIVE
              and (s.season.until is null or s.season.until >= :today)
            order by s.createdAt desc
            """)
    List<Schedule> findActiveCurrentByExcursion(@Param("excursionId") UUID excursionId,
            @Param("today") LocalDate today);
}
