package com.example.demo.excursionref.internal.infrastructure;

import com.example.demo.excursionref.internal.domain.category.Category;
import com.example.demo.excursionref.internal.domain.category.CategoryRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link CategoryRepository} over {@link CategoryJpaRepository}. */
@Repository
class CategoryRepositoryAdapter implements CategoryRepository {

    private final CategoryJpaRepository jpa;

    CategoryRepositoryAdapter(CategoryJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Category save(Category category) {
        return jpa.save(category);
    }

    @Override
    public Optional<Category> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsBySlug(String slug) {
        return jpa.existsBySlug(slug);
    }

    @Override
    public List<Category> findAll() {
        return jpa.findAll();
    }

    @Override
    public void saveAll(Collection<Category> categories) {
        jpa.saveAll(categories);
    }

    @Override
    public int nextSortOrder() {
        return jpa.nextSortOrder();
    }
}
