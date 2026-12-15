/**
 * Read <strong>inputs</strong> for the catalog module — the search, filter and sort parameters the query classes
 * accept, as records rather than long argument lists.
 *
 * <ul>
 *   <li>{@link com.example.demo.catalog.internal.queries.inputs.ExcursionSearch} — the admin / supplier listing
 *       filter (free-text name, supplier, type, publication state, classification refs, …).</li>
 *   <li>{@link com.example.demo.catalog.internal.queries.inputs.LiveExcursionSearch} — the storefront listing
 *       filter over the live projection, with its own nested filter types.</li>
 *   <li>{@link com.example.demo.catalog.internal.queries.inputs.LiveExcursionSort} — the storefront's sort
 *       options; the enum the {@code ?sort} token resolves to.</li>
 *   <li>{@link com.example.demo.catalog.internal.queries.inputs.LocationContext} — the resolved
 *       city / country / nearby context a storefront search is scoped to.</li>
 * </ul>
 */
package com.example.demo.catalog.internal.queries.inputs;
