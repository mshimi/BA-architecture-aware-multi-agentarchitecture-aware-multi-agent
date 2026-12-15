package com.example.demo.geography.internal.queries;

import com.example.demo.geography.internal.domain.site.Site;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

/**
 * Read-only access to {@link Site} for the query side. Unlike the other geography views, sites cannot be
 * projected straight into their view via JPQL (the {@code activities} {@code @ElementCollection} can't be
 * used in a constructor expression), so this returns the full slug-ordered entity list; {@code GeographyDetailCache}
 * assembles the {@link com.example.demo.geography.SiteView.Detail}s (nesting the country summary), and the
 * handler derives by-country / active / by-id / search / stats in memory.
 */
interface SiteReadRepository extends Repository<Site, UUID> {

    // activities is LAZY on the entity; the cache mapper reads it outside a transaction, so fetch-join here.
    @EntityGraph(attributePaths = "activities")
    List<Site> findAllByOrderBySlugAsc();
}
