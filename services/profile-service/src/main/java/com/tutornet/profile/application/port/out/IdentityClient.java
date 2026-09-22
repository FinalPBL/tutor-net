package com.tutornet.profile.application.port.out;

import java.util.Set;
import java.util.UUID;

public interface IdentityClient {
    record AccessContext(UUID userId, Set<String> roles, Boolean accountEnabled, Long version) {
        public boolean permits(String role) {
            return Boolean.TRUE.equals(accountEnabled) && roles.contains(role);
        }
    }

    AccessContext fetch(UUID userId);
}
