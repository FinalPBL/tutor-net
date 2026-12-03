package com.tutornet.scheduling.application.port.out;

import com.tutornet.scheduling.domain.Availability;
import com.tutornet.scheduling.domain.Session;

public interface SchedulingEvents {
    void availabilityPublished(Availability availability);

    void sessionChanged(Session session);
}
