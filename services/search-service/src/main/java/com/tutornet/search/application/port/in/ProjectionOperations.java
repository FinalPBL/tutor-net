package com.tutornet.search.application.port.in;

import com.tutornet.search.domain.ProjectionChange;
import com.tutornet.search.domain.ProjectionData;
import java.time.Instant;
import java.util.UUID;

public interface ProjectionOperations {
    void apply(ProjectionChange change);

    void refreshProfile(UUID userId);

    void refreshSkills(UUID userId);

    /**
     * Review events carry the full summary; no owner read is needed. {@code occurredAt} orders summaries, so a
     * replayed older event cannot overwrite a newer one.
     */
    void replaceReputation(UUID tutorUserId, Instant occurredAt, ProjectionData.Reputation reputation);

    /**
     * Marketplace events carry the full opportunity snapshot; no owner read is needed. {@code occurredAt} orders
     * snapshots, so a replayed older event cannot overwrite a newer one.
     */
    void replaceOpportunity(UUID opportunityId, Instant occurredAt, ProjectionData.Opportunity opportunity);
}
