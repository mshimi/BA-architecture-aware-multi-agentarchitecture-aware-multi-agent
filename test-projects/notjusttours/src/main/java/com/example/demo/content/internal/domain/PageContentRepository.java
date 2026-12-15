package com.example.demo.content.internal.domain;

import java.util.Optional;

/** Persistence port for {@link PageContent}. */
public interface PageContentRepository {

    Optional<PageContent> findByKey(String pageKey);

    PageContent save(PageContent page);

    /** Drop the saved override for {@code pageKey}, so the page's built-in defaults stand again. */
    void deleteByKey(String pageKey);
}
