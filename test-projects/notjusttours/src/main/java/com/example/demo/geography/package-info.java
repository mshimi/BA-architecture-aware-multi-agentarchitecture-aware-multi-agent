/**
 * The {@code geography} module: the administrative place hierarchy Country → City → Area → Location.
 *
 * <p>Each level is its own aggregate, identified by a {@code UUID} and referencing its parent by id
 * (a city holds a {@code countryId}, an area a {@code cityId}, a location an {@code areaId}). Country,
 * city and location names are translatable ({@code Translated<String>}, stored as a JSON column); area
 * names are plain English. {@code cover_image_id} is a loose reference into the {@code media} module
 * (no code coupling).
 *
 * <p>Public API: one write {@code *UseCase} per aggregate ({@link com.example.demo.geography.CountryUseCase},
 * {@link com.example.demo.geography.CityUseCase}, {@link com.example.demo.geography.AreaUseCase},
 * {@link com.example.demo.geography.LocationUseCase}); one read API for the whole module
 * ({@link com.example.demo.geography.GeographyQueries}) returning the {@code *View} records; one event per
 * aggregate ({@link com.example.demo.geography.GeographyEvent}); and the typed
 * {@link com.example.demo.geography.GeographyException}. Everything else (the JPA aggregates, repositories,
 * handlers, read repositories) is hidden under {@code internal}.
 */
package com.example.demo.geography;
