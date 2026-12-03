package com.tutornet.scheduling.application.port.out;

import java.util.Set;
import java.util.UUID;

public interface SchedulingActor {
    Actor current();

    record Actor(UUID userId, Set<String> authorities, boolean authenticated) {
        public boolean hasRole(String role) {
            return authorities.contains(role) || authorities.contains("ROLE_" + role);
        }
    }
}
