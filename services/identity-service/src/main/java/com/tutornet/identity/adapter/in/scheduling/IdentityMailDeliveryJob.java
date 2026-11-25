package com.tutornet.identity.adapter.in.scheduling;

import com.tutornet.identity.application.port.in.IdentityMailDelivery;
import com.tutornet.identity.platform.scheduling.JobRunner;
import org.springframework.scheduling.annotation.Scheduled;

public final class IdentityMailDeliveryJob {
    private final IdentityMailDelivery delivery;
    private final JobRunner runner;

    public IdentityMailDeliveryJob(IdentityMailDelivery delivery, JobRunner runner) {
        this.delivery = delivery;
        this.runner = runner;
    }

    @Scheduled(
            fixedDelayString = "${identity.auth.mail-delivery-interval:5s}",
            initialDelayString = "${identity.auth.mail-delivery-initial-delay:5s}")
    public void run() {
        runner.run("identity-mail-delivery", delivery::deliverBatch);
    }
}
