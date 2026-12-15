package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.language.Language;
import jakarta.validation.constraints.NotNull;
import java.util.Set;

/** Body for wholesale-replacing the excursion's guide languages. */
public record GuideLanguagesRequest(@NotNull(message = "languages is required") Set<Language> languages) {
}
