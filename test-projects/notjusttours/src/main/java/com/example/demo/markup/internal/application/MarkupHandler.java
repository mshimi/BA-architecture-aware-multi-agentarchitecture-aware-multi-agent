package com.example.demo.markup.internal.application;

import com.example.demo.markup.MarkupEvent;
import com.example.demo.markup.MarkupException;
import com.example.demo.markup.MarkupUseCase;
import com.example.demo.markup.internal.domain.Markup;
import com.example.demo.markup.internal.domain.MarkupRepository;
import com.example.demo.shared.annotations.UseCase;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Write handler for {@link MarkupUseCase}: validate → check the scope/window → write (deactivate + insert) →
 * publish {@link MarkupEvent.Changed}. Immutability lives here — a create with {@code replaceExisting}
 * deactivates every active row at the same scope whose validity window overlaps the new one and inserts the
 * new row in the same transaction, so the resolver cache (which reacts to the event) and the history stay
 * consistent. Creates and deactivations are revenue-affecting admin writes, so each leaves an INFO log line.
 */
@UseCase
class MarkupHandler implements MarkupUseCase {

    private static final Logger log = LoggerFactory.getLogger(MarkupHandler.class);

    private final MarkupRepository repository;
    private final ApplicationEventPublisher events;

    MarkupHandler(MarkupRepository repository, ApplicationEventPublisher events) {
        this.repository = repository;
        this.events = events;
    }

    @Override
    @Transactional
    public UUID create(CreateMarkup command) {
        validate(command);

        List<Markup> overlapping = repository.findActiveOverlappingAtScope(
                command.serviceType(), command.serviceId(), command.supplierId(),
                command.validFrom(), command.validUntil());
        if (!overlapping.isEmpty()) {
            if (!command.replaceExisting()) {
                Markup blocking = overlapping.getFirst();
                throw new MarkupException.ScopeConflict(blocking.id(), blocking.percentage(), blocking.createdAt());
            }
            for (Markup existing : overlapping) {
                existing.deactivate(command.adminId());
                repository.save(existing);
            }
        }

        Markup row = Markup.create(command.serviceType(), command.serviceId(), command.supplierId(),
                command.percentage(), command.note(), command.validFrom(), command.validUntil(),
                command.adminId());
        repository.save(row);
        events.publishEvent(new MarkupEvent.Changed(row.id()));
        log.info("markup created: id={} scope=({}, {}, {}) percentage={} window=[{}, {}) replaced={} by admin {}",
                row.id(), command.serviceType(), command.serviceId(), command.supplierId(), command.percentage(),
                command.validFrom(), command.validUntil(), overlapping.size(), command.adminId());
        return row.id();
    }

    @Override
    @Transactional
    public void deactivate(DeactivateMarkup command) {
        if (command.adminId() == null) {
            throw new MarkupException.MissingAdminId();
        }
        UUID markupId = command.markupId();
        if (markupId == null) {
            throw new MarkupException.MissingMarkupId();
        }
        Markup row = repository.findById(markupId)
                .orElseThrow(() -> new MarkupException.NotFound(markupId));
        if (!row.deactivate(command.adminId())) {
            throw new MarkupException.AlreadyDeactivated(markupId);
        }
        repository.save(row);
        events.publishEvent(new MarkupEvent.Changed(row.id()));
        log.info("markup deactivated: id={} by admin {}", markupId, command.adminId());
    }

    /** The number multiplies every affected storefront price, so a fat-fingered value must not pass (F2). */
    private static final BigDecimal MAX_PERCENTAGE = BigDecimal.valueOf(1000);

    private static void validate(CreateMarkup command) {
        BigDecimal percentage = command.percentage();
        if (percentage == null || percentage.signum() < 0) {
            throw new MarkupException.InvalidPercentage();
        }
        if (percentage.stripTrailingZeros().scale() > 2) {
            // The column is numeric(38,2): a finer value would be silently rounded on insert, storing a
            // different rule than the one the admin saw acknowledged.
            throw new MarkupException.InvalidPercentage("markup: percentage supports at most 2 decimal places");
        }
        if (percentage.compareTo(MAX_PERCENTAGE) > 0) {
            throw new MarkupException.InvalidPercentage("markup: percentage must be <= " + MAX_PERCENTAGE);
        }
        if (command.serviceId() != null && command.serviceType() == null) {
            throw new MarkupException.InvalidScope();
        }
        if (command.validFrom() != null && command.validUntil() != null
                && !command.validFrom().isBefore(command.validUntil())) {
            throw new MarkupException.InvalidValidityWindow();
        }
        if (command.adminId() == null) {
            throw new MarkupException.MissingAdminId();
        }
    }
}
