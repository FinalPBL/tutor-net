package com.tutornet.profile.application.port.in;

import com.tutornet.profile.application.port.in.dto.Responses.PublicTutor;
import java.util.UUID;

public interface InternalProjectionPort {
    record Projection(UUID userId, boolean tutorPublic, PublicTutor tutor) {}

    record Author(String displayName, String avatarUrl, String updatedAt) {}

    Projection get(UUID userId);

    Author author(UUID userId);
}
