package com.example.demo.content.internal.queries;

import com.example.demo.content.internal.domain.pages.Section;
import java.time.Instant;
import java.util.List;

/** Admin read of a page's content — its ordered typed sections plus when it was last changed. */
public record PageContentView(String pageKey, List<Section> sections, Instant updatedAt) {
}
