package com.example.demo.getyourguide.internal.web.inbound;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.booking.*;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import com.example.demo.getyourguide.internal.domain.reservation.SupplierReservationReference;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.web.inbound.request.*;
import com.example.demo.getyourguide.internal.web.inbound.response.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

/**
 * GYG's book contract. Every new ticket comes from a persisted confirmation, never an in-memory store.
 * The currency and retail prices are taken as sent, in any ISO 4217 code, because the Supplier API
 * forbids failing a booking because of them. Add-on items are ignored: this supplier offers none.
 */
@RestController
@RequestMapping({"${app.getyourguide.base-path:}/1", "${app.getyourguide.test.base-path:${app.getyourguide.base-path:}}/1"})
public class GygBookingConfirmationController {
    private final ConfirmBookingUseCase bookings;
    private final GygProperties properties;
    private final ChannelEnvironment environment;

    public GygBookingConfirmationController(ConfirmBookingUseCase bookings, GygProperties properties,
            @Value("${app.getyourguide.availability.environment:PRODUCTION}") ChannelEnvironment environment) {
        this.bookings = bookings; this.properties = properties; this.environment = environment;
    }

    @PostMapping({"/book", "/book/"})
    public GygResponse book(@RequestBody BookRequest request, HttpServletRequest http) {
        var d = GygRequestParser.requireData(request.getData());
        var id = new SupplierProductId(GygRequestParser.requireText(d.getProductId(), "productId"));
        var reference = new SupplierReservationReference(GygRequestParser.requireText(d.getReservationReference(), "reservationReference"));
        var start = GygRequestParser.parseDateTime(d.getDateTime(), "dateTime");
        var currency = GygRequestParser.requireText(d.getCurrency(), "currency");
        var items = d.getBookingItems();
        if (items == null || items.isEmpty() || items.size() > 100) throw new IllegalArgumentException("Provide 1–100 booking items");
        List<ParticipantLine> party = new ArrayList<>();
        List<SuppliedRetailPrice.Line> prices = new ArrayList<>();
        for (var item : items) {
            if (item == null || item.getRetailPrice() == null || item.getRetailPrice() < 0)
                throw new IllegalArgumentException("Every item requires a nonnegative retailPrice in minor units");
            var category = TicketCategory.valueOf(GygRequestParser.requireText(item.getCategory(), "category"));
            int count = item.getCount() == null ? 1 : item.getCount();
            if (count < 1) throw new IllegalArgumentException("Ticket count must be positive");
            party.add(new ParticipantLine(category, count, item.getGroupSize()));
            prices.add(new SuppliedRetailPrice.Line(category, count, item.getGroupSize(), item.getRetailPrice()));
        }
        if (d.getTravelers() != null && (d.getTravelers().size() > 100 || d.getTravelers().stream().anyMatch(Objects::isNull)))
            throw new IllegalArgumentException("Invalid traveler records");
        var travelers = d.getTravelers() == null ? List.<Traveler>of()
                : d.getTravelers().stream().map(t -> new Traveler(t.getFirstName(), t.getLastName(), t.getEmail(), t.getPhoneNumber())).toList();
        var details = d.getTravelerHotel() == null && d.getComment() == null && d.getLanguage() == null ? Optional.<PickupDetails>empty()
                : Optional.of(new PickupDetails(d.getTravelerHotel(), null, d.getComment(), d.getLanguage()));
        boolean test = !properties.test().basePath().equals(properties.basePath())
                && http.getRequestURI().substring(http.getContextPath().length()).startsWith(properties.test().basePath() + "/1/");
        var command = new ConfirmBookingUseCase.Command(test ? ChannelEnvironment.SANDBOX : environment, reference, id,
                new GygReferences(GygRequestParser.requireText(d.getGygBookingReference(), "gygBookingReference"), d.getGygActivityReference()),
                new Departure(start.toLocalDate(), start.toLocalTime(), start.getOffset(), start.getOffset()), new ParticipantConfiguration(party),
                new SuppliedRetailPrice(currency, prices, SuppliedRetailPrice.total(prices), false), travelers, details);
        return bookings.execute(command).fold(b -> GygResponse.ok(new BookedResponse(b.tickets().stream().map(t -> new TicketLine(
                GygTicketCategory.valueOf(t.category().name()), t.code(), GygTicketCodeType.valueOf(t.codeType().name()))).toList(), b.reference().value())), failure -> {
            var code = switch (failure.kind()) {
                case NOT_FOUND, RESERVATION_EXPIRED, REFERENCE_MISMATCH -> GygErrorCode.INVALID_RESERVATION;
                case INVALID_TICKET_CATEGORY -> GygErrorCode.INVALID_TICKET_CATEGORY;
                case INVALID_INPUT, INVALID_STATE -> GygErrorCode.VALIDATION_FAILURE;
                default -> GygErrorCode.INTERNAL_SYSTEM_FAILURE;
            };
            var extras = new HashMap<String, Object>();
            if (code == GygErrorCode.INVALID_TICKET_CATEGORY)
                failure.issues().stream().filter(i -> "ticketCategory".equals(i.field())).findFirst().ifPresent(i -> extras.put("ticketCategory", i.message()));
            return GygResponse.error(code, failure.message(), extras);
        });
    }
}
