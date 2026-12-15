package com.example.demo.excursionref;

/**
 * Where a booking field's value is pre-filled from when the customer starts a booking. A definition-level hint on
 * a {@code BookingField}: the admin picks a source, and at add-to-cart time the value is resolved from the signed-in
 * customer's known data and seeded into the answer slot (editable — the customer can override it).
 *
 * <p>Two tiers of source, all optional (the customer may not have the datum, and a guest has none — then the field
 * stays empty as before):
 * <ul>
 *   <li>Identity — {@link #CUSTOMER_FULL_NAME} / {@link #CUSTOMER_EMAIL}: read straight off the authenticated
 *       principal, no profile needed.</li>
 *   <li>Profile — {@link #CUSTOMER_PHONE} / {@link #CUSTOMER_NATIONALITY} / {@link #CUSTOMER_BIRTHDATE}: read from
 *       the customer's saved profile when present.</li>
 * </ul>
 *
 * <p>{@link #NONE} (the default) means no pre-fill — the field is always shown empty.
 */
public enum PrefillSource {

    /** No pre-fill; the field is always shown empty. */
    NONE,

    /** The customer's display name (identity — always available for a signed-in customer). */
    CUSTOMER_FULL_NAME,

    /** The customer's account email (identity). */
    CUSTOMER_EMAIL,

    /** The customer's saved phone number (profile; empty when not provided). */
    CUSTOMER_PHONE,

    /** The customer's saved nationality — an ISO 3166-1 alpha-2 code (profile; empty when not provided). */
    CUSTOMER_NATIONALITY,

    /** The customer's saved birthdate — ISO {@code yyyy-MM-dd} (profile; empty when not provided). */
    CUSTOMER_BIRTHDATE
}
