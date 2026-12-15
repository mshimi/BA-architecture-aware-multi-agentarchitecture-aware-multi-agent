package com.example.demo.transferref.internal.application;

import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.transferref.TransferExtraUseCase;
import com.example.demo.transferref.TransferRefException;
import com.example.demo.transferref.internal.domain.transferextra.Dimensions;
import com.example.demo.transferref.internal.domain.transferextra.TransferExtra;
import com.example.demo.transferref.internal.domain.transferextra.TransferExtraContent;
import com.example.demo.transferref.internal.domain.transferextra.TransferExtraRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link TransferExtraUseCase}. */
@UseCase
class TransferExtraHandler implements TransferExtraUseCase {

    private final TransferExtraRepository extras;

    TransferExtraHandler(TransferExtraRepository extras) {
        this.extras = extras;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        englishTitle(command.title()).ifPresent(title -> {
            if (extras.existsByEnglishTitle(title)) {
                throw new TransferRefException.DuplicateTransferExtra(title);
            }
        });
        // Mint the id here (the aggregate exposes no accessor): it is the return value.
        UUID id = UUID.randomUUID();
        TransferExtra extra = TransferExtra.register(id,
                TransferExtraContent.of(command.title(), command.description()),
                Dimensions.of(command.length(), command.width(), command.height()),
                command.paxValue());
        extras.save(extra);
        return id;
    }

    @Override
    @Transactional
    public void update(Update command) {
        boolean anySpec = command.length() != null || command.width() != null || command.height() != null
                || command.paxValue() != null;
        boolean allSpecs = command.length() != null && command.width() != null && command.height() != null
                && command.paxValue() != null;
        if (anySpec && !allSpecs) {
            // A half-supplied spec group used to be silently dropped (F1) — reject it instead.
            throw new IllegalArgumentException("length, width, height and pax value must be provided together");
        }
        TransferExtra extra = require(command.id());
        if (command.title() != null) {
            englishTitle(command.title()).ifPresent(title -> {
                if (extras.existsByEnglishTitleExcluding(title, command.id())) {
                    throw new TransferRefException.DuplicateTransferExtra(title);
                }
            });
            extra.updateContent(TransferExtraContent.of(command.title(), command.description()));
        }
        if (allSpecs) {
            extra.updateSpecs(Dimensions.of(command.length(), command.width(), command.height()),
                    command.paxValue());
        }
        if (command.active() != null) {
            if (command.active()) {
                extra.activate();
            } else {
                extra.deactivate();
            }
        }
        extras.save(extra);
    }

    /** The English title used as the uniqueness proxy; extras without one never collide (F2). */
    private static Optional<String> englishTitle(Translated<String> title) {
        return title.getExact(Language.ENGLISH).filter(text -> !text.isBlank());
    }

    private TransferExtra require(UUID id) {
        return extras.findById(id).orElseThrow(() -> new TransferRefException.TransferExtraNotFound(id));
    }
}
