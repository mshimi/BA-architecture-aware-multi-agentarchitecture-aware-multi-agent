package com.example.demo.email.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.email.domain.EmailMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * The dev {@link LoggingEmailSender} IS its log output — on a laptop with no mail server, the log line is
 * where the verification and password-reset links appear, ready to click. {@link OutputCaptureExtension}
 * makes that contract testable: recipient, subject and body (the link!) must all surface, and the banner
 * must say the mail was NOT sent so a log reader never mistakes it for real delivery.
 */
@ExtendWith(OutputCaptureExtension.class)
class LoggingEmailSenderTest {

    @Test
    void writesTheWholeMessageToTheLogAndSaysItWasNotSent(CapturedOutput output) {
        new LoggingEmailSender().send(new EmailMessage(
                "ada@example.com",
                "Verify your email",
                "Click https://notjusttours.com/verify?token=abc123 to activate your account."));

        assertThat(output)
                .contains("not sent")
                .contains("ada@example.com")
                .contains("Verify your email")
                .contains("https://notjusttours.com/verify?token=abc123");
    }
}
