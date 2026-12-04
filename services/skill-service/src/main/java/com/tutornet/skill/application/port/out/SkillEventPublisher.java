package com.tutornet.skill.application.port.out;

import java.util.Map;
import com.tutornet.skill.domain.TutorCapability;

public interface SkillEventPublisher {
    void publish(String eventType, String key, Map<String, Object> payload);

    default void publishSearchSnapshot(TutorCapability capability) {}
}
