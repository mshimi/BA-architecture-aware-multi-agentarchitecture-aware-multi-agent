package com.example.demo.content.internal.domain;

import java.util.List;
import java.util.Optional;

/** Persistence port for {@link PageLocaleReadiness}. */
public interface PageLocaleReadinessRepository {

    Optional<PageLocaleReadiness> findByKey(String pageKey);

    List<PageLocaleReadiness> all();

    PageLocaleReadiness save(PageLocaleReadiness readiness);
}
