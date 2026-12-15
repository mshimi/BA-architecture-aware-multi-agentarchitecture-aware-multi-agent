/**
 * The {@code favorites} module: excursion "likes" — a small, high-churn aggregate that any storefront visitor
 * (guest or signed-in) can grow without bound, kept out of {@code customer} so liking never touches the profile.
 *
 * <p><strong>Aggregate:</strong> {@code FavoriteExcursion} — one like (visitor ↔ excursion slug). Liking inserts
 * a row; unliking deletes it; the {@code (user_id, excursion_id)} pair is unique. The owner is the acting
 * principal's id (a signed-in user's account id, or a guest's guest id).
 *
 * <p><strong>Public API</strong> (this package): {@link com.example.demo.favorites.FavoriteQueries} (a visitor's
 * liked slugs, for the storefront heart) and {@link com.example.demo.favorites.FavoriteEvent} (one
 * {@code StateChanged} per like/unlike). Everything else lives under {@code internal}.
 *
 * <p><strong>Guest merge:</strong> reacts to the {@code security} module's {@code GuestAuthenticated} event
 * (via {@code FavoriteMergeListener}) to re-own a guest's likes onto the account they sign in as — the
 * favourites counterpart to {@code booking}'s cart merge. Depends on {@code security} for that event and
 * {@code shared} for the stereotype annotations; references the {@code catalog} excursion by slug only (no code
 * coupling). {@code security} does not depend on {@code favorites}, so the listener introduces no cycle.
 */
package com.example.demo.favorites;
