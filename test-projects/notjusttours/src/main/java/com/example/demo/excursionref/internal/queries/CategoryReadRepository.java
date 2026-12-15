package com.example.demo.excursionref.internal.queries;

import com.example.demo.excursionref.CategoryView;
import com.example.demo.excursionref.internal.domain.category.Category;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only projection of {@link Category} into {@link CategoryView.Detail} (CQRS read side). Loads the full
 * ordered list; active / by-id / search are derived in memory (cached via {@code ExcursionRefDetailCache}).
 */
interface CategoryReadRepository extends Repository<Category, UUID> {

    String SELECT = "select new com.example.demo.excursionref.CategoryView$Detail("
            + "c.id, c.slug, c.active, c.sortOrder, c.coverImageId, c.name) from Category c ";

    @Query(SELECT + "order by c.sortOrder, c.slug")
    List<CategoryView.Detail> findAllDetails();
}
