package com.example.demo.getyourguide.internal.audit;

import com.google.auth.oauth2.GoogleCredentials;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/** Disabled until the topic, authenticated push subscription and IAM have been provisioned. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.getyourguide.audit.enabled", havingValue = "true")
@EnableConfigurationProperties(GygAuditConfiguration.Settings.class)
class GygAuditConfiguration {
    @ConfigurationProperties("app.getyourguide.audit")
    record Settings(String topic, String subscription, Duration publishTimeout, String pushAudience, String pushServiceAccount) {
        Settings {
            if (topic == null || !topic.matches("projects/[a-z0-9-]+/topics/[A-Za-z][A-Za-z0-9._~-]+"))
                throw new IllegalArgumentException("GYG audit requires a Pub/Sub topic resource name");
            if (subscription == null || !subscription.matches("projects/[a-z0-9-]+/subscriptions/[A-Za-z][A-Za-z0-9._~-]+"))
                throw new IllegalArgumentException("GYG audit requires a Pub/Sub subscription resource name");
            publishTimeout = publishTimeout == null ? Duration.ofSeconds(1) : publishTimeout;
            if (publishTimeout.isNegative() || publishTimeout.isZero() || publishTimeout.compareTo(Duration.ofSeconds(5)) > 0)
                throw new IllegalArgumentException("GYG audit publish timeout must be positive and at most 5 seconds");
            if (pushAudience == null || !pushAudience.startsWith("https://") || java.net.URI.create(pushAudience).getHost() == null)
                throw new IllegalArgumentException("GYG audit requires an HTTPS push audience");
            if (pushServiceAccount == null || !pushServiceAccount.matches("[a-zA-Z0-9._-]+@[a-zA-Z0-9.-]+\\.iam\\.gserviceaccount\\.com"))
                throw new IllegalArgumentException("GYG audit requires a push service account email");
        }
    }

    @Bean(destroyMethod = "close")
    GygPubSubAuditQueue gygAuditQueue(Settings settings, MeterRegistry meters) throws IOException {
        var credentials = GoogleCredentials.getApplicationDefault().createScoped("https://www.googleapis.com/auth/pubsub");
        // Resolve the first token at startup rather than the first GYG booking request.
        credentials.refreshIfExpired();
        return new GygPubSubAuditQueue(settings, HttpClient.newBuilder()
                .connectTimeout(GygPubSubAuditQueue.STARTUP_TIMEOUT).build(), () -> {
                    credentials.refreshIfExpired();
                    return credentials.getAccessToken().getTokenValue();
                }, meters);
    }

    // Boot announces ACCEPTING_TRAFFIC only after runners finish. Use the same HTTP client and
    // credentials as real publishes, after other beans have initialized, while readiness is false.
    @Bean ApplicationRunner gygAuditPublisherStartup(GygPubSubAuditQueue queue) {
        return args -> queue.initialize();
    }

    @Bean GygAuditStore gygAuditStore(JdbcTemplate jdbc, PlatformTransactionManager transactions) {
        return new GygAuditStore(jdbc, transactions);
    }

}
