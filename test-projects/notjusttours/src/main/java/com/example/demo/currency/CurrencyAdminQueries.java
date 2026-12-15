package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;
import java.util.List;

/**
 * Admin (back-office) read side of the {@code currency} model — the queries behind the currency
 * management screen at {@code /admin/platform/currencies}.
 *
 * <p>Distinct from {@link CurrencyQueries}, which serves the hot path from an in-memory cache and pads
 * the result with <em>every</em> supported {@link Currency} (defaulting the ones with no row). The admin
 * must instead see the database exactly as it is — only the currencies actually registered, read fresh on
 * every call so a change shows immediately — hence a separate, uncached port. An implementation lives
 * under {@code internal/queries}.
 */
public interface CurrencyAdminQueries {

    /**
     * The currencies actually persisted in the database, read straight from it (uncached) and ordered by
     * code. Unlike {@link CurrencyQueries#getAllCurrencies}, absent currencies are <em>not</em> padded in.
     */
    List<CurrencyView.Detail> getAllInDb();

    /**
     * The supported {@link Currency}s not yet registered in the database — the candidates an admin can add
     * via {@link RegisterCurrencyUseCase}.
     */
    List<Currency> getRegisterable();
}
