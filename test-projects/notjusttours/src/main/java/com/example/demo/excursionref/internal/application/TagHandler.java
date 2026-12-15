package com.example.demo.excursionref.internal.application;

import com.example.demo.excursionref.ExcursionRefException;
import com.example.demo.excursionref.TagUseCase;
import com.example.demo.excursionref.internal.domain.tag.Tag;
import com.example.demo.excursionref.internal.domain.tag.TagRepository;
import com.example.demo.shared.annotations.UseCase;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link TagUseCase}. */
@UseCase
class TagHandler implements TagUseCase {

    private final TagRepository tags;

    TagHandler(TagRepository tags) {
        this.tags = tags;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        String slug = RequiredEnglish.slugOf(command.name(), "name");
        if (tags.existsBySlug(slug)) {
            throw new ExcursionRefException.SlugAlreadyExists(slug);
        }
        Tag tag = Tag.register(command.name(), slug, command.createdBy());
        return tags.save(tag).id();
    }

    @Override
    @Transactional
    public void updateName(UpdateName command) {
        // The slug is frozen at creation (a stable storefront reference key — D1), so a rename can no
        // longer collide and needs no uniqueness re-check.
        Tag tag = require(command.id());
        tag.rename(command.name());
        tags.save(tag);
    }

    @Override
    @Transactional
    public void changeState(ChangeState command) {
        Tag tag = require(command.id());
        if (command.active()) {
            tag.activate();
        } else {
            tag.deactivate();
        }
        tags.save(tag);
    }

    private Tag require(UUID id) {
        return tags.findById(id).orElseThrow(() -> new ExcursionRefException.TagNotFound(id));
    }
}
