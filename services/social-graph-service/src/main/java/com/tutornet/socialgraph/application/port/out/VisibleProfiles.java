package com.tutornet.socialgraph.application.port.out;

import java.util.List;
import java.util.UUID;

public interface VisibleProfiles {
    List<ProfileCard> lookup(List<UUID> ids);

    record ProfileCard(UUID userId, String fullName, String avatarUrl, String role) {}
}
