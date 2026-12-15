package com.example.demo.media.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.shared.cron.CronJob;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * The sweepers exist under the DEFAULT configuration — {@code media.sweepers.enabled} now defaults to true,
 * so both beans register as {@link CronJob}s and their {@code POST /internal/cron/{name}} triggers resolve.
 * This is the regression net for the gate quietly flipping back to off: staged-upload recovery is mandatory
 * wherever {@code stageAsync} runs.
 */
@SpringBootTest
class MediaSweeperWiringTest {

    @Autowired
    List<CronJob> cronJobs;

    @Test
    void bothSweepersAreLiveByDefault() {
        assertThat(cronJobs).extracting(CronJob::name)
                .contains("orphaned-media-sweep", "staged-upload-recovery");
    }
}
