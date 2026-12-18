package com.tutornet.scheduling.application.port.in;

import com.tutornet.scheduling.domain.Availability;
import com.tutornet.scheduling.domain.Session;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

public interface SchedulingOperations {
    ReviewEligibilityEvidence reviewEligibility(UUID learningRelationshipId);

    Availability publishAvailability(Instant startsAt, Instant endsAt, ZoneId timeZone);

    List<Availability> listAvailability(UUID tutorUserId, int page, int size);

    void cancelAvailability(UUID availabilityId);

    Session requestSession(UUID relationshipId, UUID availabilityId);

    List<Session> listSessions(int page, int size);

    Session getSession(UUID sessionId);

    Session confirmSession(UUID sessionId);

    Session cancelSession(UUID sessionId, String reason);

    Session confirmCompletion(UUID sessionId, boolean completed);
}
