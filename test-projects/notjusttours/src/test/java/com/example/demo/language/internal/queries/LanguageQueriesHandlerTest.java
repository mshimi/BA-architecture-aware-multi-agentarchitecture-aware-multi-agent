package com.example.demo.language.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.language.Language;
import com.example.demo.language.LanguageEvent;
import com.example.demo.language.LanguageQueryInput;
import com.example.demo.language.LanguageView;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LanguageQueriesHandlerTest {

    @Mock
    LanguageReadRepository repository;

    private LanguageQueriesHandler handler() {
        return new LanguageQueriesHandler(repository);
    }

    private static LanguageView.Detail detail(Language code, boolean web, boolean service) {
        return new LanguageView.Detail(code, web, service, false, 0);
    }

    @Test
    void returnsEveryLanguageWhenUnfilteredAndCachesAfterTheFirstLoad() {
        when(repository.findAllDetails()).thenReturn(List.of(
                detail(Language.GERMAN, true, true),
                detail(Language.FRENCH, false, true)));
        LanguageQueriesHandler handler = handler();

        List<LanguageView> first = handler.getAllLanguages(LanguageQueryInput.builder().build());
        List<LanguageView> second = handler.getAllLanguages(null);

        // the full enum set, persisted rows merged over enum defaults
        assertThat(first).extracting(LanguageView::code).containsExactlyInAnyOrder(Language.values());
        assertThat(second).hasSize(Language.values().length);
        verify(repository, times(1)).findAllDetails(); // second call served from cache
    }

    @Test
    void filtersByRequiredFlag() {
        when(repository.findAllDetails()).thenReturn(List.of(
                new LanguageView.Detail(Language.GERMAN, true, true, true, 0),   // required
                new LanguageView.Detail(Language.FRENCH, false, true, false, 0))); // not required

        List<LanguageView> required = handler().getAllLanguages(LanguageQueryInput.builder().required(true).build());

        assertThat(required).extracting(LanguageView::code).containsExactly(Language.GERMAN);
    }

    @Test
    void unregisteredLanguagesAppearWithDefaults() {
        when(repository.findAllDetails()).thenReturn(List.of(detail(Language.GERMAN, true, true)));

        List<LanguageView> all = handler().getAllLanguages(null);

        LanguageView.Detail unregistered = all.stream()
                .map(LanguageView.Detail.class::cast)
                .filter(d -> d.code() == Language.SPANISH)
                .findFirst()
                .orElseThrow();
        assertThat(unregistered.enabledForWeb()).isFalse();
        assertThat(unregistered.enabledForService()).isFalse();
        assertThat(unregistered.sortOrder()).isZero();
    }

    @Test
    void filtersByEnabledForWeb() {
        when(repository.findAllDetails()).thenReturn(List.of(
                detail(Language.GERMAN, true, true),
                detail(Language.FRENCH, false, true)));

        List<LanguageView> web = handler().getAllLanguages(
                LanguageQueryInput.builder().enabledForWeb(true).build());

        assertThat(web).extracting(LanguageView::code).containsExactly(Language.GERMAN);
    }

    @Test
    void filtersByEnabledForService() {
        when(repository.findAllDetails()).thenReturn(List.of(
                detail(Language.GERMAN, true, true),
                detail(Language.FRENCH, false, false)));

        List<LanguageView> service = handler().getAllLanguages(
                LanguageQueryInput.builder().enabledForService(true).build());

        assertThat(service).extracting(LanguageView::code).containsExactly(Language.GERMAN);
    }

    @Test
    void languageEventInvalidatesCacheSoTheNextQueryReloads() {
        when(repository.findAllDetails()).thenReturn(List.of(detail(Language.GERMAN, true, true)));
        LanguageQueriesHandler handler = handler();

        handler.getAllLanguages(null);
        handler.onLanguageChanged(new LanguageEvent.Registered(Language.GERMAN, "test-admin"));
        handler.getAllLanguages(null);

        verify(repository, times(2)).findAllDetails();
    }
}
