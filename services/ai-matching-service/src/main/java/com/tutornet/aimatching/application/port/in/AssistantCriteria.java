package com.tutornet.aimatching.application.port.in;

import com.tutornet.aimatching.domain.DeliveryMode;

public record AssistantCriteria(String subjectId, String gradeId, String deliveryMode) {
    public static AssistantCriteria of(String subjectId, String gradeId, DeliveryMode deliveryMode) {
        return new AssistantCriteria(subjectId, gradeId, deliveryMode == null ? null : deliveryMode.name());
    }
}
