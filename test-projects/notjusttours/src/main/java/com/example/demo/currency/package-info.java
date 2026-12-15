/**
 * The platform's runtime currency configuration: which {@link com.example.demo.shared.domain.money.Currency}
 * enum values are registered, active, client-facing (sales), which single one is the <strong>base</strong>,
 * and each currency's exchange rate quoted against that base (direction: 1 base unit = rate units of the
 * currency).
 *
 * <p><strong>Shape.</strong> Written only through the five admin use cases behind
 * {@code /api/admin/currencies}. Read three ways: the cached, enum-padded {@link
 * com.example.demo.currency.CurrencyQueries} (storefront switcher, cookie resolution), the uncached
 * {@link com.example.demo.currency.CurrencyAdminQueries} (admin screen, DB-exact), and the
 * {@link com.example.demo.currency.CurrencyConverter} SPI — the single conversion seam cart, catalog and
 * transfers convert money through. {@code convert} is <em>best-effort, display only</em> (a missing rate
 * returns the amount unconverted); anything that moves money must use {@code convertStrict}, which throws
 * {@link com.example.demo.currency.CurrencyException.ExchangeRateRequired} instead.
 *
 * <p><strong>Domain.</strong> The aggregate root is the whole {@code CurrencyCatalog}, not the row: the
 * set-wide "at most one base" invariant must live in one consistency boundary (backed by the
 * {@code uq_currencies_single_base} partial index). Rows are internal members with package-private
 * mutators.
 *
 * <p><strong>Error channel — a deliberate deviation.</strong> Use cases here throw the sealed
 * {@link com.example.demo.currency.CurrencyException} variants across the use-case boundary and the admin
 * controller maps them exhaustively, rather than returning the house {@code Result}. The sealed set plus
 * the exhaustive switch gives the same totality guarantee with less ceremony for a module whose failures
 * are all admin-facing rule violations; new modules should prefer {@code Result} unless they share that
 * profile.
 *
 * <p>Outbound, this module <em>implements</em> one foreign SPI: {@code shared}'s
 * {@link com.example.demo.shared.web.ResourceVersionSource} (see {@code internal/infrastructure}), reporting the
 * sales-currency list's fingerprint as {@code X-Currency-Version} so clients can cache the switcher. Because the
 * fingerprint covers only what the public payload carries, an exchange-rate update leaves it untouched.
 */
package com.example.demo.currency;
