package com.tutornet.scheduling.application.port.out;

import com.tutornet.scheduling.domain.Availability;
import com.tutornet.scheduling.domain.Session;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SchedulingStore {
    List<RelationshipSessionSummary> summarizeRelationship(UUID relationshipId);

    record RelationshipSessionSummary(UUID learnerUserId, UUID tutorUserId, long completedSessionCount) {}

    void insertAvailability(Availability availability);

    Optional<Availability> findAvailability(UUID id);

    Optional<Availability> lockAvailability(UUID id);

    List<Availability> listAvailability(UUID tutorUserId);

    List<Availability> listAvailability(UUID tutorUserId, int size, long offset);

    default long advanceAvailabilityRevision(UUID tutorUserId) {
        return 1L;
    }

    void cancelAvailability(UUID id);

    void insertSession(Session session);

    Optional<Session> findSession(UUID id);

    Optional<Session> lockSession(UUID id);

    List<Session> listSessions(UUID userId, int size, long offset);

    void updateSession(Session session);
}
