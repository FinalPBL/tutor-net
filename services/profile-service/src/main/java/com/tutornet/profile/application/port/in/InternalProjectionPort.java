package com.tutornet.profile.application.port.in;

import com.tutornet.profile.application.port.in.dto.Responses.PublicTutor;
import java.util.UUID;

public interface InternalProjectionPort {
    record Projection(UUID userId, boolean tutorPublic, PublicTutor tutor) {}

    Projection get(UUID userId);
}
