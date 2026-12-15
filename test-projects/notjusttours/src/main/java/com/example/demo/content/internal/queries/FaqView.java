package com.example.demo.content.internal.queries;

import com.example.demo.content.internal.domain.faq.FaqCategory;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/** Read model for a FAQ — its id, category, translated question / answer, and whether it is active. */
public record FaqView(UUID id, FaqCategory category, Translated<String> question, Translated<String> answer,
        boolean active) {
}
