package com.example.demo.excursionref.internal.application;

import com.example.demo.excursionref.ExcursionRefEvent;
import com.example.demo.excursionref.ExcursionRefException;
import com.example.demo.excursionref.ReviewPointUseCase;
import com.example.demo.excursionref.internal.domain.reviewpoint.ReviewPoint;
import com.example.demo.excursionref.internal.domain.reviewpoint.ReviewPointRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link ReviewPointUseCase}. */
@UseCase
class ReviewPointHandler implements ReviewPointUseCase {

    private final ReviewPointRepository reviewPoints;
    private final ApplicationEventPublisher events;

    ReviewPointHandler(ReviewPointRepository reviewPoints, ApplicationEventPublisher events) {
        this.reviewPoints = reviewPoints;
        this.events = events;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        String slug = RequiredEnglish.slugOf(command.label(), "label");
        if (reviewPoints.existsBySlug(slug)) {
            throw new ExcursionRefException.SlugAlreadyExists(slug);
        }
        // No position given → after the current last one; a default of 0 would jump every new row to the front.
        int sortOrder = command.sortOrder() != null ? command.sortOrder() : reviewPoints.nextSortOrder();
        ReviewPoint point = ReviewPoint.register(command.label(), slug, command.iconKey(), sortOrder,
                command.createdBy());
        return reviewPoints.save(point).id();
    }

    @Override
    @Transactional
    public void update(Update command) {
        ReviewPoint point = require(command.id());
        point.update(command.label(), command.iconKey());
        reviewPoints.save(point);
    }

    @Override
    @Transactional
    public void changeState(ChangeState command) {
        ReviewPoint point = require(command.id());
        if (command.active()) {
            point.activate();
        } else {
            point.deactivate();
        }
        reviewPoints.save(point);
    }

    @Override
    @Transactional
    public void changeSortOrder(ChangeSortOrder command) {
        ReviewPoint point = require(command.id());
        point.changeSortOrder(command.sortOrder());
        reviewPoints.save(point);
    }

    /**
     * The whole list in one transaction: positions are the list indexes, applied through {@code reposition} (no
     * per-row event), then ONE {@code ReviewPointsReordered} for the read-side cache.
     */
    @Override
    @Transactional
    public void reorder(Reorder command) {
        List<ReviewPoint> all = reviewPoints.findAll();
        Map<UUID, ReviewPoint> byId = all.stream().collect(Collectors.toMap(ReviewPoint::id, Function.identity()));
        Reorders.requireComplete("review point", command.ids(), byId.keySet());
        for (int i = 0; i < command.ids().size(); i++) {
            byId.get(command.ids().get(i)).reposition(i);
        }
        reviewPoints.saveAll(all);
        events.publishEvent(new ExcursionRefEvent.ReviewPointsReordered());
    }

    private ReviewPoint require(UUID id) {
        return reviewPoints.findById(id).orElseThrow(() -> new ExcursionRefException.ReviewPointNotFound(id));
    }
}
