package com.tutornet.scheduling.application.port.out;

import com.tutornet.scheduling.domain.Availability;
import com.tutornet.scheduling.domain.Session;
import java.util.List;
import java.util.UUID;

public interface SchedulingEvents {
    void availabilityPublished(Availability availability);

    default void availabilitySnapshot(UUID tutorUserId, long revision, List<Availability> current) {}

    void sessionChanged(Session session);
}
