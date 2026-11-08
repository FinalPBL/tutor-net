package com.tutornet.identity.adapter.in.scheduling;

import com.tutornet.identity.application.port.in.AuthOperations;
import com.tutornet.identity.platform.scheduling.JobRunner;
import org.springframework.scheduling.annotation.Scheduled;

public final class ExpiredTokenCleanupJob {
    private final AuthOperations auth;
    private final JobRunner runner;

    public ExpiredTokenCleanupJob(AuthOperations auth, JobRunner runner) {
        this.auth = auth;
        this.runner = runner;
    }

    @Scheduled(fixedDelayString = "${identity.auth.token-cleanup-interval:1m}")
    public void run() {
        // One bounded batch per tick; competing instances skip locked rows.
        runner.run("identity-expired-token-cleanup", () -> auth.purgeExpiredTokens());
    }
}
