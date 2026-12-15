package com.example.demo.support.internal.web;

import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.support.internal.application.AddTicketNoteUseCase;
import com.example.demo.support.internal.application.CloseTicketUseCase;
import com.example.demo.support.internal.application.ReplyToTicketUseCase;
import com.example.demo.support.internal.application.SetTicketAssignmentUseCase;
import com.example.demo.support.internal.application.SetTicketBookingLinkUseCase;
import com.example.demo.support.internal.application.SetTicketCategoryUseCase;
import com.example.demo.support.internal.application.SetTicketPriorityUseCase;
import com.example.demo.support.internal.application.SetTicketSubjectUseCase;
import com.example.demo.support.internal.application.SetTicketWaitingStateUseCase;
import com.example.demo.support.internal.application.StartCustomerChatUseCase;
import com.example.demo.support.internal.domain.TicketCategory;
import com.example.demo.support.internal.domain.TicketPriority;
import com.example.demo.support.internal.domain.TicketStatus;
import com.example.demo.support.internal.domain.WaitingState;
import com.example.demo.support.internal.queries.InboxPage;
import com.example.demo.support.internal.queries.InboxStatsView;
import com.example.demo.support.internal.queries.SupportQueriesHandler;
import com.example.demo.support.internal.queries.TicketDetailView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * The staff support surface ({@code /api/admin/support}, auto-gated {@code ROLE_ADMIN}). The full inbox with filters,
 * a ticket's detail (thread incl. notes + audit log), and the actions — reply, private note, close, and the metadata
 * edits. Every write returns the refreshed detail. The acting admin comes from {@code @CurrentAdmin}.
 */
@RestController
@RequestMapping("/api/admin/support")
class AdminSupportController {

    private final SupportQueriesHandler queries;
    private final ReplyToTicketUseCase reply;
    private final AddTicketNoteUseCase addNote;
    private final CloseTicketUseCase close;
    private final SetTicketPriorityUseCase setPriority;
    private final SetTicketCategoryUseCase setCategory;
    private final SetTicketSubjectUseCase setSubject;
    private final SetTicketBookingLinkUseCase setBookingLink;
    private final SetTicketAssignmentUseCase setAssignment;
    private final SetTicketWaitingStateUseCase setWaitingState;
    private final StartCustomerChatUseCase startChat;

    AdminSupportController(SupportQueriesHandler queries, ReplyToTicketUseCase reply, AddTicketNoteUseCase addNote,
            CloseTicketUseCase close, SetTicketPriorityUseCase setPriority, SetTicketCategoryUseCase setCategory,
            SetTicketSubjectUseCase setSubject, SetTicketBookingLinkUseCase setBookingLink,
            SetTicketAssignmentUseCase setAssignment, SetTicketWaitingStateUseCase setWaitingState,
            StartCustomerChatUseCase startChat) {
        this.queries = queries;
        this.reply = reply;
        this.addNote = addNote;
        this.close = close;
        this.setPriority = setPriority;
        this.setCategory = setCategory;
        this.setSubject = setSubject;
        this.setBookingLink = setBookingLink;
        this.setAssignment = setAssignment;
        this.setWaitingState = setWaitingState;
        this.startChat = startChat;
    }

    @GetMapping
    InboxPage inbox(@RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) WaitingState waitingState,
            @RequestParam(required = false) UUID assignedAdminId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return queries.inbox(status, waitingState, assignedAdminId, page, size);
    }

    @GetMapping("/stats")
    InboxStatsView stats() {
        return queries.inboxStats();
    }

    @GetMapping("/{ticketId}")
    TicketDetailView detail(@PathVariable UUID ticketId) {
        return queries.ticketDetail(ticketId);
    }

    /**
     * Start (or reply into) a conversation with a customer. Contextual: the target's identity is supplied — the admin
     * is messaging a customer they are already viewing (e.g. from a booking / customer screen).
     */
    @PostMapping(value = "/start-chat", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    TicketDetailView startChat(@CurrentAdmin UserRole.AdminRole admin,
            @RequestParam UUID targetUserId,
            @RequestParam(required = false) String targetEmail,
            @RequestParam(required = false) String targetName,
            @RequestParam(name = "body", required = false, defaultValue = "") String body,
            @RequestParam(required = false) String originBookingId,
            @RequestPart(name = "files", required = false) List<MultipartFile> files) {
        UUID ticketId = startChat.execute(new StartCustomerChatUseCase.Command(
                admin.id(), targetUserId, targetEmail, targetName, body, originBookingId, files));
        return queries.ticketDetail(ticketId);
    }

    @PostMapping(value = "/{ticketId}/reply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    TicketDetailView reply(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID ticketId,
            @RequestParam(name = "body", required = false, defaultValue = "") String body,
            @RequestPart(name = "files", required = false) List<MultipartFile> files) {
        reply.execute(new ReplyToTicketUseCase.Command(ticketId, admin.id(), body, files));
        return queries.ticketDetail(ticketId);
    }

    @PostMapping(value = "/{ticketId}/notes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    TicketDetailView note(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID ticketId,
            @RequestParam(name = "body", required = false, defaultValue = "") String body,
            @RequestPart(name = "files", required = false) List<MultipartFile> files) {
        addNote.execute(new AddTicketNoteUseCase.Command(ticketId, admin.id(), body, files));
        return queries.ticketDetail(ticketId);
    }

    @PostMapping("/{ticketId}/close")
    TicketDetailView close(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID ticketId) {
        close.execute(new CloseTicketUseCase.Command(ticketId, admin.id()));
        return queries.ticketDetail(ticketId);
    }

    @PatchMapping("/{ticketId}/priority")
    TicketDetailView priority(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID ticketId,
            @Valid @RequestBody PriorityRequest request) {
        setPriority.execute(new SetTicketPriorityUseCase.Command(ticketId, admin.id(), request.priority()));
        return queries.ticketDetail(ticketId);
    }

    @PatchMapping("/{ticketId}/category")
    TicketDetailView category(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID ticketId,
            @Valid @RequestBody CategoryRequest request) {
        setCategory.execute(new SetTicketCategoryUseCase.Command(ticketId, admin.id(), request.category()));
        return queries.ticketDetail(ticketId);
    }

    @PatchMapping("/{ticketId}/subject")
    TicketDetailView subject(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID ticketId,
            @Valid @RequestBody SubjectRequest request) {
        setSubject.execute(new SetTicketSubjectUseCase.Command(ticketId, admin.id(), request.subject()));
        return queries.ticketDetail(ticketId);
    }

    @PatchMapping("/{ticketId}/booking-link")
    TicketDetailView bookingLink(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID ticketId,
            @RequestBody BookingLinkRequest request) {
        setBookingLink.execute(new SetTicketBookingLinkUseCase.Command(ticketId, admin.id(), request.bookingId()));
        return queries.ticketDetail(ticketId);
    }

    @PatchMapping("/{ticketId}/assignment")
    TicketDetailView assignment(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID ticketId,
            @RequestBody AssignmentRequest request) {
        setAssignment.execute(new SetTicketAssignmentUseCase.Command(ticketId, admin.id(),
                request.assignedAdminId()));
        return queries.ticketDetail(ticketId);
    }

    @PatchMapping("/{ticketId}/waiting-state")
    TicketDetailView waitingState(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID ticketId,
            @Valid @RequestBody WaitingStateRequest request) {
        setWaitingState.execute(new SetTicketWaitingStateUseCase.Command(ticketId, admin.id(),
                request.waitingState()));
        return queries.ticketDetail(ticketId);
    }

    record PriorityRequest(@NotNull TicketPriority priority) {
    }

    record CategoryRequest(@NotNull TicketCategory category) {
    }

    record SubjectRequest(@NotBlank String subject) {
    }

    record BookingLinkRequest(String bookingId) {
    }

    record AssignmentRequest(UUID assignedAdminId) {
    }

    record WaitingStateRequest(@NotNull WaitingState waitingState) {
    }
}
