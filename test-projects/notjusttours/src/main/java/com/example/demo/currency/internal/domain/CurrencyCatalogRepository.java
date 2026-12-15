package com.example.demo.currency.internal.domain;

/**
 * Domain repository (port) for the {@link CurrencyCatalog} aggregate.
 *
 * <p>Because the catalog is the aggregate root, the repository deals in the whole catalog rather
 * than individual currencies: {@link #load()} reconstitutes it from all persisted member rows, and
 * {@link #save(CurrencyCatalog)} persists the changed members and publishes the events the catalog
 * accumulated.
 *
 * <p>Deliberately framework-agnostic: it does <em>not</em> extend any Spring Data interface so the
 * domain stays free of persistence concerns. An adapter under {@code internal/infrastructure}
 * implements this port.
 */
public interface CurrencyCatalogRepository {

    /**
     * Loads the full currency catalog from its persisted member rows.
     *
     * @return the reconstituted catalog (empty of members if none have been registered yet)
     */
    CurrencyCatalog load();

    /**
     * Persists the catalog's member rows. Domain events are not collected by the catalog itself —
     * each mutated {@link AppCurrency} member registers its own events, and saving the members
     * through Spring Data publishes (then clears) them.
     */
    void save(CurrencyCatalog catalog);
}