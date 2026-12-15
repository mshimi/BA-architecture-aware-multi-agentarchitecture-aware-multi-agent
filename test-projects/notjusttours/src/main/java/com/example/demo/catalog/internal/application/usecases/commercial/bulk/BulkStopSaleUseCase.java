package com.example.demo.catalog.internal.application.usecases.commercial.bulk;

import com.example.demo.catalog.CommercialsEvent;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleInput;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Shuts the same date range across many excursions in one atomic transaction — the weather-day / public-holiday
 * move that used to mean opening every excursion by hand. Each excursion gets its own ordinary stop-sale row
 * (immutable, liftable individually later); {@code dryRun} previews the exact target list without writing.
 * All-or-nothing: one unknown excursion id fails the whole batch, because a half-applied blackout is worse
 * than a rejected one.
 */
@UseCase
public class BulkStopSaleUseCase {

    private final ExcursionCommercialsRepository repo;
    private final ApplicationEventPublisher events;

    public BulkStopSaleUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        this.repo = repo;
        this.events = events;
    }

    /** @param dryRun preview only — resolve and validate every target, write nothing. */
    public record Command(List<UUID> excursionIds, StopSaleInput input, boolean dryRun) {
    }

    /** One planned/applied line; {@code stopSaleId} is null in a dry run. */
    public record Line(UUID excursionId, String slug, UUID stopSaleId) {
    }

    @Transactional
    public Result<List<Line>, CommercialsException> execute(Command command) {
        try {
            List<Line> lines = new ArrayList<>();
            for (UUID excursionId : command.excursionIds()) {
                ExcursionCommercials commercials = repo.findByIdForEdit(excursionId)
                        .orElseThrow(() -> new CommercialsException.CommercialsNotFound(excursionId));
                if (command.dryRun()) {
                    lines.add(new Line(excursionId, commercials.slug(), null));
                    continue;
                }
                UUID stopSaleId = commercials.addStopSale(command.input());
                repo.save(commercials);
                events.publishEvent(new CommercialsEvent.Changed(excursionId));
                lines.add(new Line(excursionId, commercials.slug(), stopSaleId));
            }
            return Result.success(lines);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
