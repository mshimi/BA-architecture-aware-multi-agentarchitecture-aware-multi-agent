package com.example.demo.media.internal.infrastructure;

import org.springframework.boot.task.ThreadPoolTaskExecutorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * A dedicated, bounded executor for CPU/memory-heavy media work (image rendition generation, video poster
 * grabs). This work used to ride the general {@code applicationTaskExecutor}: eight concurrent 15&nbsp;MB
 * image decodes is a real memory spike (see {@code docs/infrastructure.md}), and a burst of uploads could
 * crowd out every other async task in the app.
 *
 * <p>Bounds: pool = CPU count (the work is CPU-bound; more threads only multiply peak memory), a short
 * queue, and <strong>caller-runs</strong> when full — back-pressure slows the submitting event thread
 * instead of silently dropping a job. A dropped/failed rendition is recoverable anyway (the image is left
 * without renditions and {@code MediaProcessingReconcileJob} retries it), but degrading gracefully beats
 * relying on the sweep.
 */
@Configuration
class MediaProcessingConfig {

    @Bean("mediaProcessingExecutor")
    ThreadPoolTaskExecutor mediaProcessingExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        int cpus = Runtime.getRuntime().availableProcessors();
        executor.setCorePoolSize(Math.max(2, Math.min(cpus, 4)));
        executor.setMaxPoolSize(Math.max(2, Math.min(cpus, 4)));
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("media-proc-");
        executor.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        return executor;
    }

    /**
     * Boot's {@code applicationTaskExecutor} auto-configuration backs off as soon as <em>any</em>
     * {@code Executor} bean exists — defining the media pool above would otherwise silently remove the
     * general-purpose executor every by-type {@code TaskExecutor} injection in the app relies on. Recreate
     * it here from Boot's own builder (so {@code spring.task.execution.*} properties still apply), primary
     * as before (see {@code SchedulingConfig}).
     */
    @Bean(name = "applicationTaskExecutor")
    @Primary
    ThreadPoolTaskExecutor applicationTaskExecutor(ThreadPoolTaskExecutorBuilder builder) {
        return builder.build();
    }
}
