package com.example.demo.geography.internal.infrastructure;

import com.example.demo.geography.internal.domain.site.Site;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link Site}. Package-private — used only by the adapter. */
interface SiteJpaRepository extends JpaRepository<Site, UUID> {

    boolean existsBySlug(String slug);
}
