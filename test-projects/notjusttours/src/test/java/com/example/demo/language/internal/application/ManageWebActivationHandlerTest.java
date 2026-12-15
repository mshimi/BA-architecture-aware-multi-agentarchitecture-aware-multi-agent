package com.example.demo.language.internal.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.language.Language;
import com.example.demo.language.LanguageCommands;
import com.example.demo.language.internal.domain.AppLanguage;
import com.example.demo.language.internal.domain.AppLanguageRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ManageWebActivationHandlerTest {

    @Mock
    AppLanguageRepository repository;

    @Test
    void activatesWebForAServiceEnabledLanguageAndSaves() {
        AppLanguage german = AppLanguage.register(Language.GERMAN, 1, "admin");
        german.activateForService(); // registration seeds inactive; web requires service on
        when(repository.findByCode(Language.GERMAN)).thenReturn(Optional.of(german));
        ManageWebActivationHandler handler = new ManageWebActivationHandler(repository);

        handler.execute(new LanguageCommands.WebActivation(Language.GERMAN));

        verify(repository).save(german);
    }

    @Test
    void refusesWebActivationWhenServiceDisabledAndDoesNotSave() {
        AppLanguage german = AppLanguage.register(Language.GERMAN, 1, "admin"); // service off from birth
        when(repository.findByCode(Language.GERMAN)).thenReturn(Optional.of(german));
        ManageWebActivationHandler handler = new ManageWebActivationHandler(repository);

        assertThatThrownBy(() -> handler.execute(new LanguageCommands.WebActivation(Language.GERMAN)))
                .isInstanceOf(IllegalStateException.class);

        verify(repository, never()).save(any());
    }
}
