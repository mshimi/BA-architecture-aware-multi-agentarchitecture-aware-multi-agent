/**
 * The request DTOs of the inbound Supplier API — one class per shape GetYourGuide sends, spelled exactly as
 * their spec names the fields. Deserialization-only immutable classes: every request arrives wrapped in
 * {@code data}, unknown fields are ignored (they add fields without notice), numbers are wrapper types so an
 * omitted one is a validation message rather than a zero, and enumerated values stay STRINGS on purpose — an
 * unknown ticket category must become the contract's error answer, not a deserialization failure. The
 * {@link com.example.demo.getyourguide.internal.web.inbound.request.GygRequestParser} is the one seam that
 * turns these strings into domain values.
 */
package com.example.demo.getyourguide.internal.web.inbound.request;
