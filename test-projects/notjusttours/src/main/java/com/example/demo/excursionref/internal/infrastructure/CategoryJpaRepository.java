package com.example.demo.excursionref.internal.infrastructure;

import com.example.demo.excursionref.internal.domain.category.Category;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Spring Data repository for {@link Category}. Package-private — used only by the adapter. */
interface CategoryJpaRepository extends JpaRepository<Category, UUID> {

    boolean existsBySlug(String slug);

    /** {@code max(sortOrder) + 1}; {@code -1 + 1 = 0} on an empty table, so a fresh list starts at position 0. */
    @Query("select coalesce(max(c.sortOrder), -1) + 1 from Category c")
    int nextSortOrder();
}
