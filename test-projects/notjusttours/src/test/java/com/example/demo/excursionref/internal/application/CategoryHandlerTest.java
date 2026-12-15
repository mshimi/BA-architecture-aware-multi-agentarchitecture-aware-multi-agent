package com.example.demo.excursionref.internal.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.demo.excursionref.CategoryUseCase;
import com.example.demo.excursionref.internal.domain.category.CategoryRepository;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class CategoryHandlerTest {

    @Mock
    CategoryRepository categories;

    @Mock
    CoverImages coverImages;

    @Mock
    ApplicationEventPublisher events;

    /**
     * A1: the required-language set is admin-configurable and not guaranteed to contain English, but the
     * slug IS derived from the English name — the gap must be a mapped 400 (IllegalArgumentException), not
     * the unmapped IllegalStateException Translated.get used to throw (a 500).
     */
    @Test
    void createWithoutEnglishNameIsA400NotA500() {
        CategoryHandler handler = new CategoryHandler(categories, coverImages, events);
        Translated<String> germanOnly = new Translated<>(Map.of(Language.GERMAN, "Tauchen"));

        assertThatThrownBy(() -> handler.create(new CategoryUseCase.Create(germanOnly, 0, null, "test")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("English");

        verify(categories, never()).save(any());
    }
}
