package com.example.demo.support.internal.web;

import com.example.demo.support.internal.application.OpenContactTicketUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The storefront contact form ({@code POST /api/public/contact} — {@code /api/public/**} is permit-all, and
 * the path is on {@code AuthRateLimitFilter}'s list so a script can't flood the desk). Answers {@code 202}
 * with no body on purpose: an anonymous caller gets no ticket id to probe, and the form's promise is
 * "we'll email you", not "track this here".
 */
@RestController
@RequestMapping("/api/public/contact")
class PublicContactController {

    private final OpenContactTicketUseCase openTicket;

    PublicContactController(OpenContactTicketUseCase openTicket) {
        this.openTicket = openTicket;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    void contact(@Valid @RequestBody ContactRequest request) {
        openTicket.execute(new OpenContactTicketUseCase.Command(
                request.name(), request.email(), request.subject(), request.bookingReference(), request.message()));
    }

    record ContactRequest(
            @NotBlank(message = "name is required") @Size(max = 200) String name,
            @NotBlank(message = "email is required") @Email @Size(max = 320) String email,
            @Size(max = 300) String subject,
            @Size(max = 40) String bookingReference,
            @NotBlank(message = "message is required") @Size(max = 4000) String message) {
    }
}
