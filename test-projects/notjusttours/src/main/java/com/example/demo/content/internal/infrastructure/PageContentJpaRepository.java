package com.example.demo.content.internal.infrastructure;

import com.example.demo.content.internal.domain.PageContent;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data store for {@link PageContent} — package-private. */
interface PageContentJpaRepository extends JpaRepository<PageContent, String> {
}
