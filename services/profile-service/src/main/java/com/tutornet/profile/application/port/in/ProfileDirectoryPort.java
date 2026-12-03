package com.tutornet.profile.application.port.in;

import java.util.List;
import java.util.UUID;

public interface ProfileDirectoryPort {
    int MAX_LOOKUP = 30;

    List<ProfileCard> visibleProfiles(UUID viewer, List<UUID> candidates);

    record ProfileCard(UUID userId, String fullName, String avatarUrl, String role) {}
}
