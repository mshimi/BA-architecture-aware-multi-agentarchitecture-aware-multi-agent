package com.example.demo.transferref.internal.application;

import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.transferref.TransferRefException;
import com.example.demo.transferref.TransferReviewPointUseCase;
import com.example.demo.shared.domain.Slugs;
import com.example.demo.transferref.internal.domain.transferreviewpoint.TransferReviewPoint;
import com.example.demo.transferref.internal.domain.transferreviewpoint.TransferReviewPointRepository;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Write handler for the {@link TransferReviewPointUseCase}. The slug is derived here from the English label
 * (as in {@code excursionref}) and checked for uniqueness before registering — the check-then-act race is
 * closed by the table's unique constraint.
 */
@UseCase
class TransferReviewPointHandler implements TransferReviewPointUseCase {

    private final TransferReviewPointRepository reviewPoints;

    TransferReviewPointHandler(TransferReviewPointRepository reviewPoints) {
        this.reviewPoints = reviewPoints;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        String slug = Slugs.from(englishLabel(command.label()));
        if (reviewPoints.existsBySlug(slug)) {
            throw new TransferRefException.SlugAlreadyExists(slug);
        }
        TransferReviewPoint point = TransferReviewPoint.register(command.label(), slug, command.iconKey(),
                command.routes(), command.sortOrder(), command.createdBy());
        return reviewPoints.save(point).id();
    }

    @Override
    @Transactional
    public void update(Update command) {
        TransferReviewPoint point = reviewPoints.findById(command.id())
                .orElseThrow(() -> new TransferRefException.TransferReviewPointNotFound(command.id()));
        point.update(command.label(), command.iconKey(), command.routes(), command.sortOrder());
        if (Boolean.TRUE.equals(command.active())) {
            point.activate();
        } else if (Boolean.FALSE.equals(command.active())) {
            point.deactivate();
        }
        reviewPoints.save(point);
    }

    /**
     * The slug source. Read through {@code raw()} rather than {@code Translated.get(ENGLISH)}: the latter
     * throws {@link IllegalStateException} when English is absent, which surfaces as an unmapped 500. An
     * {@link IllegalArgumentException} is mapped to 400 by {@code shared/web}.
     */
    private static String englishLabel(Translated<String> label) {
        String english = label == null ? null : label.raw().get(Language.ENGLISH);
        if (english == null || english.isBlank()) {
            throw new IllegalArgumentException(
                    "label must carry an English translation — the slug is derived from it");
        }
        return english;
    }
}
