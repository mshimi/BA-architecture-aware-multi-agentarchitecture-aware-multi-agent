package com.example.demo.excursionref.internal.queries;

import com.example.demo.excursionref.TagView;
import com.example.demo.excursionref.internal.domain.tag.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only projection of {@link Tag} into {@link TagView.Detail} (CQRS read side). Loads the full ordered list;
 * active / by-id / search are derived in memory (cached via {@code ExcursionRefDetailCache}).
 */
interface TagReadRepository extends Repository<Tag, UUID> {

    String SELECT = "select new com.example.demo.excursionref.TagView$Detail("
            + "t.id, t.slug, t.active, t.name) from Tag t ";

    // By slug, not name: the name column now holds the converter's JSON text, whose raw ordering is
    // meaningless. The slug is the frozen English-derived key, so this keeps the old effective order.
    @Query(SELECT + "order by t.slug")
    List<TagView.Detail> findAllDetails();
}
