package com.tutornet.search.application.port.in;

import com.tutornet.search.domain.ProjectionChange;
import com.tutornet.search.domain.ProjectionData;
import java.util.UUID;

public interface ProjectionOperations {
    void apply(ProjectionChange change);

    void refreshProfile(UUID userId);

    void refreshSkills(UUID userId);

    /** Review events carry the full summary; no owner read is needed. */
    void replaceReputation(UUID tutorUserId, ProjectionData.Reputation reputation);

    /** Marketplace events carry the full opportunity snapshot; no owner read is needed. */
    void replaceOpportunity(UUID opportunityId, ProjectionData.Opportunity opportunity);
}
