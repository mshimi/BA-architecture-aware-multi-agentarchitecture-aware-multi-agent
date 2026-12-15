package com.example.demo.excursionref.internal.application;

import com.example.demo.excursionref.CategoryUseCase;
import com.example.demo.excursionref.ExcursionRefException;
import com.example.demo.excursionref.internal.domain.category.Category;
import com.example.demo.excursionref.internal.domain.category.CategoryRepository;
import com.example.demo.excursionref.ExcursionRefEvent;
import com.example.demo.shared.annotations.UseCase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/** Write handler for the {@link CategoryUseCase}. */
@UseCase
class CategoryHandler implements CategoryUseCase {

    private static final String ENTITY_TYPE = "excursion_category";

    private final CategoryRepository categories;
    private final CoverImages coverImages;
    private final ApplicationEventPublisher events;

    CategoryHandler(CategoryRepository categories, CoverImages coverImages, ApplicationEventPublisher events) {
        this.categories = categories;
        this.coverImages = coverImages;
        this.events = events;
    }

    @Override
    @Transactional
    public UUID create(Create command) {
        String slug = RequiredEnglish.slugOf(command.name(), "name");
        if (categories.existsBySlug(slug)) {
            throw new ExcursionRefException.SlugAlreadyExists(slug);
        }
        // No position given → after the current last one; a default of 0 would jump every new row to the front.
        int sortOrder = command.sortOrder() != null ? command.sortOrder() : categories.nextSortOrder();
        Category category = Category.register(command.name(), slug, sortOrder, command.createdBy());
        if (CoverImages.isPresent(command.image())) {
            category.setCoverImage(coverImages.upload(ENTITY_TYPE, category.id(), command.image()));
        }
        return categories.save(category).id();
    }

    @Override
    @Transactional
    public void updateName(UpdateName command) {
        Category category = require(command.id());
        category.rename(command.name());
        categories.save(category);
    }

    @Override
    @Transactional
    public void changeState(ChangeState command) {
        Category category = require(command.id());
        if (command.active()) {
            category.activate();
        } else {
            category.deactivate();
        }
        categories.save(category);
    }

    @Override
    @Transactional
    public void changeSortOrder(ChangeSortOrder command) {
        Category category = require(command.id());
        category.changeSortOrder(command.sortOrder());
        categories.save(category);
    }

    /**
     * The whole list in one transaction: positions are the list indexes, applied through {@code reposition} (no
     * per-row event), then ONE {@code CategoriesReordered} for the read-side cache.
     */
    @Override
    @Transactional
    public void reorder(Reorder command) {
        List<Category> all = categories.findAll();
        Map<UUID, Category> byId = all.stream().collect(Collectors.toMap(Category::id, Function.identity()));
        Reorders.requireComplete("category", command.ids(), byId.keySet());
        for (int i = 0; i < command.ids().size(); i++) {
            byId.get(command.ids().get(i)).reposition(i);
        }
        categories.saveAll(all);
        events.publishEvent(new ExcursionRefEvent.CategoriesReordered());
    }

    @Override
    @Transactional
    public void setCoverImage(SetCoverImage command) {
        Category category = require(command.id());
        UUID previous = category.coverImageId();
        category.setCoverImage(coverImages.upload(ENTITY_TYPE, category.id(), command.image()));
        categories.save(category);
        coverImages.requestDelete(previous);
    }

    @Override
    @Transactional
    public void removeCoverImage(RemoveCoverImage command) {
        Category category = require(command.id());
        UUID previous = category.coverImageId();
        category.removeCoverImage();
        categories.save(category);
        coverImages.requestDelete(previous);
    }

    private Category require(UUID id) {
        return categories.findById(id).orElseThrow(() -> new ExcursionRefException.CategoryNotFound(id));
    }
}
