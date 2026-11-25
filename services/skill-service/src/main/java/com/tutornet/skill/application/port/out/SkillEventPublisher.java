package com.tutornet.skill.application.port.out;

import java.util.Map;

public interface SkillEventPublisher {
    void publish(String eventType, String key, Map<String, Object> payload);
}
