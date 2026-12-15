package com.example.demo.language.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.language.Language;
import com.example.demo.language.LanguageCommands;
import com.example.demo.language.internal.domain.AppLanguage;
import com.example.demo.language.internal.domain.AppLanguageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RegisterLanguageHandlerTest {

    @Mock
    AppLanguageRepository repository;

    @Test
    void registersAndSavesANewLanguage() {
        when(repository.save(any(AppLanguage.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RegisterLanguageHandler handler = new RegisterLanguageHandler(repository);

        handler.execute(new LanguageCommands.LanguageRegistration(Language.GERMAN, 1, "admin"));

        ArgumentCaptor<AppLanguage> captor = ArgumentCaptor.forClass(AppLanguage.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue()).isNotNull();
    }
}
