package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.currency.CurrencyView.Detail;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;

/**
 * Integration tests for the admin currency queries: {@code getAllInDb} returns only the persisted
 * currencies (not the cache's padded full enum), and {@code getRegisterable} is the complement.
 */
@ApplicationModuleTest
class CurrencyAdminQueriesIntegrationTest {

    @Autowired
    RegisterCurrencyUseCase register;

    @Autowired
    CurrencyAdminQueries adminQueries;

    @Test
    void getAllInDbReturnsOnlyPersistedCurrencies() {
        register.execute(new RegisterCurrencyUseCase.Command(Currency.GBP));

        List<Currency> inDb = adminQueries.getAllInDb().stream().map(Detail::code).toList();

        assertThat(inDb).contains(Currency.GBP);        // persisted → present
        assertThat(inDb).doesNotContain(Currency.EGP);  // never registered → absent (cache would pad it in)
    }

    @Test
    void getRegisterableExcludesPersistedAndIncludesAbsent() {
        register.execute(new RegisterCurrencyUseCase.Command(Currency.USD));

        List<Currency> registerable = adminQueries.getRegisterable();

        assertThat(registerable).doesNotContain(Currency.USD); // already in the database
        assertThat(registerable).contains(Currency.EGP);       // not yet registered
    }
}