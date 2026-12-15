package com.example.demo.email.web.admin;

import com.example.demo.email.application.EmailMessages;
import com.example.demo.email.application.SaveEmailTemplateUseCase;
import com.example.demo.email.application.TemplateStore;
import com.example.demo.email.domain.template.EmailTemplate;
import com.example.demo.email.domain.template.EmailTemplateKind;
import com.example.demo.email.domain.EmailMessage;
import com.example.demo.email.domain.EmailSender;
import com.example.demo.email.domain.template.EmailTemplateRepository;
import com.example.demo.email.domain.template.TemplateCopy;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The email-template editor ({@code /api/admin/email-templates}, ROLE_ADMIN via the global admin rule).
 *
 * <p><strong>The list is the enum, not the table.</strong> Every mail appears whether or not anybody has edited
 * it — a mail running on its built-in copy is the ordinary case, and an editor that only listed saved rows
 * would show nothing at all on a fresh install. Each entry carries {@code overridden} so the screen can tell
 * "as shipped" from "changed by us".
 *
 * <p><strong>This module was a pure reactor until now.</strong> Nothing else here is called synchronously; the
 * package javadoc says so. These three routes are the deliberate exception, and the only inbound surface —
 * sending stays event-driven.
 *
 * <p>DELETE means "back to the built-in copy", not "delete the mail": there is no such thing as a mail that
 * does not exist, only one nobody has reworded.
 */
@RestController
@RequestMapping("/api/admin/email-templates")
class EmailTemplateAdminController {

    private final EmailTemplateRepository templates;
    private final TemplateStore store;
    private final SaveEmailTemplateUseCase save;
    private final EmailMessages messages;
    private final EmailSender sender;

    EmailTemplateAdminController(EmailTemplateRepository templates, TemplateStore store,
            SaveEmailTemplateUseCase save, EmailMessages messages, EmailSender sender) {
        this.templates = templates;
        this.store = store;
        this.save = save;
        this.messages = messages;
        this.sender = sender;
    }

    /** Every mail the platform sends, edited or not, in enum order. */
    @GetMapping
    List<EmailTemplateView> list(@CurrentAdmin UserRole.AdminRole admin) {
        Map<EmailTemplateKind, EmailTemplate> overrides = templates.findAll().stream()
                .collect(Collectors.toMap(EmailTemplate::kind, Function.identity()));
        return Arrays.stream(EmailTemplateKind.values())
                .map(kind -> view(kind, Optional.ofNullable(overrides.get(kind))))
                .toList();
    }

    /** One mail — the copy in force, plus what may be substituted into it. */
    @GetMapping("/{kind}")
    EmailTemplateView one(@CurrentAdmin UserRole.AdminRole admin, @PathVariable EmailTemplateKind kind) {
        return view(kind, templates.findByKind(kind));
    }

    /**
     * Replace the wording. 422 when the copy names a placeholder the mail cannot substitute, when English is
     * missing, or when a subject is not a single line.
     */
    @PutMapping("/{kind}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void put(@CurrentAdmin UserRole.AdminRole admin, @PathVariable EmailTemplateKind kind,
            @Valid @RequestBody EmailTemplateRequest request) {
        save.execute(new SaveEmailTemplateUseCase.Command(kind, request.toCopy(), admin.id()));
    }

    /** Drop the override — the mail goes back to the copy it ships with. */
    @DeleteMapping("/{kind}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset(@CurrentAdmin UserRole.AdminRole admin, @PathVariable EmailTemplateKind kind) {
        save.resetToDefault(kind);
        store.evictAll();
    }

    /**
     * Render the copy in the editor against sample values — the draft, not the saved row.
     *
     * <p>The whole point of a preview is to see a mistake before a customer does, so this deliberately does NOT
     * fall back to the built-in copy the way a real send does: an unresolved placeholder shows up here as
     * braces, which is exactly the feedback the admin came for.
     */
    @PostMapping("/{kind}/preview")
    EmailPreviewView preview(@CurrentAdmin UserRole.AdminRole admin, @PathVariable EmailTemplateKind kind,
            @Valid @RequestBody EmailPreviewRequest request) {
        EmailMessage rendered = messages.preview(kind, request.language(), request.toCopy(), null);
        return new EmailPreviewView(rendered.subject(), rendered.body(), rendered.html());
    }

    /**
     * Send the draft to a real address, so it can be judged in a real client. Nothing is saved — a test send is
     * how you find out that the button looks wrong in Outlook, and needing to publish first would mean testing
     * on customers.
     */
    @PostMapping("/{kind}/test-send")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void testSend(@CurrentAdmin UserRole.AdminRole admin, @PathVariable EmailTemplateKind kind,
            @Valid @RequestBody EmailPreviewRequest request) {
        if (request.to() == null || request.to().isBlank()) {
            throw new SaveEmailTemplateUseCase.InvalidEmailTemplate("a test send needs an address to send to");
        }
        sender.send(messages.preview(kind, request.language(), request.toCopy(), request.to().trim()));
    }

    private EmailTemplateView view(EmailTemplateKind kind, Optional<EmailTemplate> override) {
        TemplateCopy copy = override.map(EmailTemplate::copy).orElseGet(() -> store.inForce(kind));
        return new EmailTemplateView(
                kind,
                copy.subject(),
                copy.body(),
                kind.variables(),
                copy.missingLanguages(),
                override.isPresent(),
                override.map(EmailTemplate::revision).orElse(null),
                override.map(EmailTemplate::updatedAt).orElse(null),
                override.map(EmailTemplate::updatedBy).orElse(null));
    }
}
