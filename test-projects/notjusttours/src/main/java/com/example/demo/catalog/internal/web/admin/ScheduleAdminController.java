package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.commercial.schedule.CloseScheduleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.schedule.OpenScheduleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.schedule.ReplaceScheduleUseCase;
import com.example.demo.catalog.internal.web.CommercialsEdits;
import com.example.demo.catalog.internal.web.inputs.OpenScheduleRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for an excursion's schedules ({@code /api/admin/excursions/{id}/commercials/schedules}; ROLE_ADMIN):
 * POST to open (register) a schedule, DELETE to close (retire) one by id. Domain failures are mapped by
 * {@code CommercialsExceptionAdvice}.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/commercials/schedules")
class ScheduleAdminController {

    private final OpenScheduleUseCase openSchedule;
    private final CloseScheduleUseCase closeSchedule;
    private final ReplaceScheduleUseCase replaceSchedule;

    ScheduleAdminController(OpenScheduleUseCase openSchedule, CloseScheduleUseCase closeSchedule,
            ReplaceScheduleUseCase replaceSchedule) {
        this.openSchedule = openSchedule;
        this.closeSchedule = closeSchedule;
        this.replaceSchedule = replaceSchedule;
    }

    @PostMapping
    ResponseEntity<ScheduleCreatedResponse> open(@PathVariable UUID id, @Valid @RequestBody OpenScheduleRequest request) {
        UUID scheduleId = CommercialsEdits.orThrow(openSchedule.execute(
                new OpenScheduleUseCase.Command(id, CommercialsEdits.toScheduleInput(request))));
        return ResponseEntity.status(HttpStatus.CREATED).body(new ScheduleCreatedResponse(scheduleId.toString()));
    }

    /** The UI's "edit": retires the target and opens the corrected schedule in one transaction (immutable rows). */
    @PutMapping("/{scheduleId}")
    ResponseEntity<ScheduleCreatedResponse> replace(@PathVariable UUID id, @PathVariable UUID scheduleId,
            @Valid @RequestBody OpenScheduleRequest request) {
        UUID newScheduleId = CommercialsEdits.orThrow(replaceSchedule.execute(
                new ReplaceScheduleUseCase.Command(id, scheduleId, CommercialsEdits.toScheduleInput(request))));
        return ResponseEntity.ok(new ScheduleCreatedResponse(newScheduleId.toString()));
    }

    @DeleteMapping("/{scheduleId}")
    ResponseEntity<Void> close(@PathVariable UUID id, @PathVariable UUID scheduleId) {
        return CommercialsEdits.noContent(closeSchedule.execute(new CloseScheduleUseCase.Command(id, scheduleId)));
    }

    /** Success body: the id of the newly opened schedule. */
    record ScheduleCreatedResponse(String scheduleId) {
    }
}
