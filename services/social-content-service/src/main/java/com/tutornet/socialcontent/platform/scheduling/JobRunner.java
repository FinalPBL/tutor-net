package com.tutornet.socialcontent.platform.scheduling;

import com.tutornet.socialcontent.platform.logging.LogEventType;
import com.tutornet.socialcontent.platform.logging.LogSource;
import com.tutornet.socialcontent.platform.logging.PlatformEventLogger;
import com.tutornet.socialcontent.platform.logging.PlatformLogEvent;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.slf4j.event.Level;
import org.springframework.stereotype.Component;

@Component
public class JobRunner {
    private final Clock clock;
    private final PlatformEventLogger logger;

    public JobRunner(Clock clock, PlatformEventLogger logger) {
        this.clock = clock;
        this.logger = logger;
    }

    public void run(String jobName, Runnable action) {
        Instant start = clock.instant();
        try {
            action.run();
            log(jobName, start, null);
        } catch (RuntimeException ex) {
            log(jobName, start, ex);
            throw ex;
        }
    }

    private void log(String name, Instant start, RuntimeException ex) {
        logger.log(new PlatformLogEvent(
                start,
                clock.instant(),
                LogSource.BACKEND,
                ex == null ? Level.INFO : Level.ERROR,
                LogEventType.SCHEDULER,
                name,
                ex == null ? "Scheduled job completed" : "Scheduled job failed",
                null,
                null,
                null,
                null,
                null,
                getClass().getName(),
                name,
                Duration.between(start, clock.instant()).toMillis(),
                null,
                ex == null ? null : ex.getClass().getName(),
                Map.of()));
    }
}
