package com.example.demo.email.infrastructure;

import com.example.demo.email.domain.EmailSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Chooses the module's {@link EmailSender}: real SMTP delivery when a mail host is configured, otherwise the
 * logging sender so the account flows still work on a machine with no mail credentials.
 *
 * <p>The choice is made explicitly here rather than with competing {@code @Conditional} components, because
 * bean-ordering between two scanned candidates is not guaranteed — and "which sender is live" is exactly the
 * kind of thing that must not depend on scan order. It is logged at startup so it is never a mystery.
 */
@Configuration
class EmailInfraConfig {

    private static final Logger log = LoggerFactory.getLogger(EmailInfraConfig.class);

    @Bean
    EmailSender emailSender(ObjectProvider<JavaMailSender> mailSender,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${notification.email.from:}") String from) {

        JavaMailSender configured = mailHost.isBlank() ? null : mailSender.getIfAvailable();
        if (configured == null) {
            log.warn("notification.email: no spring.mail.host configured — emails will be LOGGED, not sent. "
                    + "Set spring.mail.* (and notification.email.from) to deliver for real.");
            return new LoggingEmailSender();
        }
        log.info("notification.email: sending via SMTP host {}", mailHost);
        return new SmtpEmailSender(configured, from);
    }
}
