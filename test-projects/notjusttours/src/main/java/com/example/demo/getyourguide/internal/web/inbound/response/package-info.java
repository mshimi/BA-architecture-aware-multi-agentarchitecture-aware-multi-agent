/**
 * The response DTOs of the inbound Supplier API — one class per shape GetYourGuide reads, spelled exactly as
 * their spec names the fields, plus the wire vocabularies as enums ({@code Gyg…} so they never collide with
 * the domain's). Everything here is serialization-only: immutable classes with no behaviour beyond the small factories
 * that copy values out of domain snapshots. Field ORDER and NAMES are the contract — change them only against
 * the spec.
 */
package com.example.demo.getyourguide.internal.web.inbound.response;
