package com.example.demo.excursionref.internal.domain.category;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link Category} aggregate. Framework-agnostic; an adapter under
 * {@code internal/infrastructure} implements it over Spring Data JPA.
 */
public interface CategoryRepository {

    Category save(Category category);

    Optional<Category> findById(UUID id);

    boolean existsBySlug(String slug);

    /** Every category, active and inactive — the bulk reorder re-sequences the whole list. */
    List<Category> findAll();

    void saveAll(Collection<Category> categories);

    /** The position after the current last one ({@code max(sortOrder) + 1}, {@code 0} on an empty list). */
    int nextSortOrder();
}
