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
class ManageServiceActivationHandlerTest {

    @Mock
    AppLanguageRepository repository;

    @Test
    void failsAndDoesNotSaveWhenLanguageIsNotRegistered() {
        when(repository.findByCode(Language.GERMAN)).thenReturn(Optional.empty());
        ManageServiceActivationHandler handler = new ManageServiceActivationHandler(repository);

        assertThatThrownBy(() -> handler.execute(new LanguageCommands.ServiceActivation(Language.GERMAN)))
                .isInstanceOf(IllegalArgumentException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void deactivatesServiceAndSaves() {
        AppLanguage german = AppLanguage.register(Language.GERMAN, 1, "admin");
        when(repository.findByCode(Language.GERMAN)).thenReturn(Optional.of(german));
        ManageServiceActivationHandler handler = new ManageServiceActivationHandler(repository);

        handler.execute(new LanguageCommands.ServiceDeactivation(Language.GERMAN));

        verify(repository).save(german);
    }
}
