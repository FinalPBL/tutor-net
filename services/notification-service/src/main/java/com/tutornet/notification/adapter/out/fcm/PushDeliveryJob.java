package com.tutornet.notification.adapter.out.fcm;

import com.tutornet.notification.application.usecase.PushDeliveryDispatcher;
import com.tutornet.notification.platform.scheduling.JobRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "firebase", name = "enabled", havingValue = "true")
public class PushDeliveryJob {
    private final PushDeliveryDispatcher dispatcher;
    private final JobRunner jobs;

    public PushDeliveryJob(PushDeliveryDispatcher dispatcher, JobRunner jobs) {
        this.dispatcher = dispatcher;
        this.jobs = jobs;
    }

    @Scheduled(fixedDelayString = "${firebase.push.poll-interval:1000}")
    public void dispatchBatch() {
        jobs.run("notification-push-delivery", dispatcher::dispatchBatch);
    }
}
