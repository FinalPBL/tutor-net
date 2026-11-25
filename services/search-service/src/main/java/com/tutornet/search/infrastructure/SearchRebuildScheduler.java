package com.tutornet.search.infrastructure;

import com.tutornet.search.application.port.in.RebuildOperations;
import com.tutornet.search.platform.scheduling.JobRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnExpression("${search.enabled:false} && ${search.worker-enabled:true}")
public class SearchRebuildScheduler {
    private final RebuildOperations operations;
    private final JobRunner jobs;

    public SearchRebuildScheduler(RebuildOperations operations, JobRunner jobs) {
        this.operations = operations;
        this.jobs = jobs;
    }

    @Scheduled(
            fixedDelayString = "${search.rebuild-poll-ms:5000}",
            initialDelayString = "${search.rebuild-poll-ms:5000}")
    public void run() {
        jobs.run("search-index-rebuild", operations::runPending);
    }
}
