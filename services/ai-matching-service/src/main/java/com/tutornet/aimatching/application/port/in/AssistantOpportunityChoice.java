package com.tutornet.aimatching.application.port.in;

import com.tutornet.aimatching.domain.DeliveryMode;
import java.util.Objects;
import java.util.UUID;

public record AssistantOpportunityChoice(
        UUID opportunityId, String title, String subjectId, String gradeId, DeliveryMode teachingMode, String status) {
    public AssistantOpportunityChoice {
        Objects.requireNonNull(opportunityId, "opportunityId must not be null");
        title = title == null ? "" : title;
        subjectId = subjectId == null ? "" : subjectId;
        gradeId = gradeId == null ? "" : gradeId;
        Objects.requireNonNull(teachingMode, "teachingMode must not be null");
        Objects.requireNonNull(status, "status must not be null");
    }
}
