package com.example.demo.shared.infrastructure;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables app-wide scheduling. Since the 2026-08 Cloud Scheduler migration only two things still use it —
 * the SSE heartbeats ({@code AdminPushRegistry}, {@code PushNotificationRegistry}) and Spring Modulith's
 * staleness monitor (a {@code SchedulingConfigurer} that needs the {@code taskScheduler}); every other cron
 * fires as a {@code POST /internal/cron/{name}} (see {@code shared.cron}). Do not remove this config: the
 * heartbeats keep SSE streams alive, and the staleness monitor is half of the event-redelivery mechanism.
 *
 * <p>The scheduler pool size stays 4 ({@code spring.task.scheduling.pool.size}) so a heartbeat never queues
 * behind another tick; Spring never catches up missed runs, so threads only decouple, never replay.
 *
 * <p>With scheduling on, Boot also registers a {@code taskScheduler} (a {@code ThreadPoolTaskScheduler}, which
 * is itself a {@code TaskExecutor}). That makes a by-type {@code TaskExecutor} injection ambiguous — the media
 * rendition / upload background handlers inject one — so we mark the general-purpose
 * {@code applicationTaskExecutor} <em>primary</em>, restoring the single obvious choice for async work while the
 * {@code taskScheduler} stays reserved for scheduled tasks.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {

    @Bean
    static BeanFactoryPostProcessor applicationTaskExecutorAsPrimary() {
        return beanFactory -> {
            if (beanFactory.containsBeanDefinition("applicationTaskExecutor")) {
                beanFactory.getBeanDefinition("applicationTaskExecutor").setPrimary(true);
            }
        };
    }
}
