package com.example.demo.currency.internal.infrastructure;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.currency.internal.domain.AppCurrency;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for the {@link AppCurrency} member rows. Package-private: it is an
 * implementation detail used only by {@link CurrencyCatalogRepositoryAdapter}, so the rest of the
 * module talks to the {@code CurrencyCatalogRepository} domain port instead.
 *
 * <p>Saving through this repository is also what publishes each member's registered
 * {@link com.example.demo.currency.CurrencyEvent}s: {@code AppCurrency} extends
 * {@code AbstractAggregateRoot}, so Spring Data drains and publishes its events on {@code save} /
 * {@code saveAll}.
 */
interface CurrencyJPARepository extends JpaRepository<AppCurrency, Currency> {
}