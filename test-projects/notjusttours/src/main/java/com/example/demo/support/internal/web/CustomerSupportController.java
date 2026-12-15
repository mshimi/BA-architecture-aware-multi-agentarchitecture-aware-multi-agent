package com.example.demo.support.internal.web;

import com.example.demo.security.CurrentCustomer;
import com.example.demo.security.UserRole;
import com.example.demo.support.internal.application.PostSupportMessageUseCase;
import com.example.demo.support.internal.queries.ChatStatusView;
import com.example.demo.support.internal.queries.ChatView;
import com.example.demo.support.internal.queries.MessageView;
import com.example.demo.support.internal.queries.SupportQueriesHandler;
import java.time.Instant;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * The customer's support chat ({@code /api/customer/support}, auto-gated {@code ROLE_CUSTOMER}). One surface — the
 * customer never sees "ticket". Poll-based: {@code GET /} returns the whole chat, {@code GET /messages?since=} the new
 * messages since a timestamp. Posting composes-and-refreshes (returns the updated chat). The actor's id/email/name
 * come straight off {@code @CurrentCustomer} and are denormalized onto the ticket on open.
 */
@RestController
@RequestMapping("/api/customer/support")
class CustomerSupportController {

    private final PostSupportMessageUseCase postMessage;
    private final SupportQueriesHandler queries;

    CustomerSupportController(PostSupportMessageUseCase postMessage, SupportQueriesHandler queries) {
        this.postMessage = postMessage;
        this.queries = queries;
    }

    @GetMapping
    ChatView myChat(@CurrentCustomer UserRole.CustomerRole customer) {
        return queries.myChat(customer.id());
    }

    @GetMapping("/messages")
    List<MessageView> newMessages(@CurrentCustomer UserRole.CustomerRole customer,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant since) {
        return queries.myNewMessages(customer.id(), since);
    }

    @GetMapping("/status")
    ChatStatusView status(@CurrentCustomer UserRole.CustomerRole customer) {
        return queries.myChatStatus(customer.id());
    }

    @PostMapping(value = "/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ChatView post(@CurrentCustomer UserRole.CustomerRole customer,
            @RequestParam(name = "body", required = false, defaultValue = "") String body,
            @RequestParam(name = "originBookingId", required = false) String originBookingId,
            @RequestPart(name = "files", required = false) List<MultipartFile> files) {
        postMessage.execute(new PostSupportMessageUseCase.Command(
                customer.id(), customer.email(), customer.displayName(), body, originBookingId, files));
        return queries.myChat(customer.id());
    }
}
