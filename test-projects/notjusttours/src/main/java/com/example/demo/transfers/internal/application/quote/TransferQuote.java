package com.example.demo.transfers.internal.application.quote;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * The nested storefront search response — a quote for the requested journey. One {@link Leg} per requested trip,
 * each echoing the requested start / target {@link Place hotel} (with its area → city → country) and its date,
 * plus the bookable {@link Option options} for that leg (cheapest-first). Assembled by {@link TransferQuoteService}
 * from the resolved places and the {@code LIVE} transfer matches.
 */
public record TransferQuote(List<Leg> trips) {

    /** One requested leg: the start / target hotel, the requested pickup date and time, and its bookable options. */
    public record Leg(Place startHotel, Place targetHotel, LocalDate date, LocalTime time, List<Option> options) {
    }

    /** A requested place (hotel/location) with its geography ancestry. */
    public record Place(UUID id, String name, Area area, City city, Country country) {
    }

    /** The area a place sits in. */
    public record Area(UUID id, String name) {
    }

    /** The city a place sits in. */
    public record City(UUID id, String name) {
    }

    /** The country a place sits in. */
    public record Country(UUID id, String isoCode, String name) {
    }

    /** One bookable transfer option for a leg. */
    public record Option(UUID tripId, Supplier supplier, Vehicle vehicle, Route route, Price price,
                         CancellationPolicy cancellationPolicy, BookingWindow bookingWindow) {
    }

    /** The supplier operating the transfer. */
    public record Supplier(String name) {
    }

    /** The vehicle and its amenities. */
    public record Vehicle(String make, String model, VehicleCategory category, int maxPax, UUID imageId,
                          Features features) {
    }

    /** The vehicle's amenities. */
    public record Features(boolean airConditioning, boolean wifi, boolean childSeat, boolean wheelchairAccessible) {
    }

    /** The matched transfer's route (area names). */
    public record Route(String startArea, String targetArea) {
    }

    /** The price in its own currency. */
    public record Price(BigDecimal amount, Currency currency) {
    }

    /** How far ahead the option is bookable and how much lead time it needs. */
    public record BookingWindow(int horizonDays, int releaseHours) {
    }
}
