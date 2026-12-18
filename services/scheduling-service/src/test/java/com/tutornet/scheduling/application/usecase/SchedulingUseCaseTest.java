package com.tutornet.scheduling.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.scheduling.application.port.out.LearningRelationshipVerifier;
import com.tutornet.scheduling.application.port.out.SchedulingActor;
import com.tutornet.scheduling.application.port.out.SchedulingEvents;
import com.tutornet.scheduling.application.port.out.SchedulingStore;
import com.tutornet.scheduling.domain.Availability;
import com.tutornet.scheduling.domain.SchedulingFailure;
import com.tutornet.scheduling.domain.Session;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class SchedulingUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-03T09:00:00Z");
    private static final UUID TUTOR = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID LEARNER = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID RELATIONSHIP = UUID.fromString("00000000-0000-4000-8000-000000000003");
    private static final UUID AVAILABILITY = UUID.fromString("00000000-0000-4000-8000-000000000004");

    @Test
    void onlyTutorCanPublishAvailability() {
        MemoryStore store = new MemoryStore();
        SchedulingUseCase useCase = useCase(store, new SchedulingActor.Actor(LEARNER, Set.of("ROLE_LEARNER"), true));

        assertThatThrownBy(() -> useCase.publishAvailability(
                        NOW.plusSeconds(3600), NOW.plusSeconds(7200), ZoneId.of("Asia/Ho_Chi_Minh")))
                .isInstanceOf(SchedulingFailure.class)
                .extracting(e -> ((SchedulingFailure) e).kind())
                .isEqualTo(SchedulingFailure.Kind.FORBIDDEN);
    }

    @Test
    void publishesDurableSearchAvailabilitySnapshotWithSourceRevision() {
        MemoryStore store = new MemoryStore();
        List<Long> revisions = new ArrayList<>();
        var useCase = new SchedulingUseCase(
                store,
                id -> new LearningRelationshipVerifier.Evidence(id, LEARNER, TUTOR, true),
                () -> new SchedulingActor.Actor(TUTOR, Set.of("ROLE_TUTOR"), true),
                new SchedulingEvents() {
                    public void availabilityPublished(Availability availability) {}

                    public void availabilitySnapshot(UUID tutor, long revision, List<Availability> current) {
                        revisions.add(revision);
                    }

                    public void sessionChanged(Session session) {}
                },
                () -> AVAILABILITY,
                Clock.fixed(NOW, ZoneId.of("UTC")));

        useCase.publishAvailability(NOW.plusSeconds(3600), NOW.plusSeconds(7200), ZoneId.of("UTC"));

        assertThat(revisions).containsExactly(1L);
    }

    @Test
    void completedSessionBecomesReviewEligibleOnlyAfterBothConfirmations() {
        MemoryStore store = new MemoryStore();
        store.availability = new Availability(
                AVAILABILITY,
                TUTOR,
                NOW.plusSeconds(3600),
                NOW.plusSeconds(7200),
                ZoneId.of("Asia/Ho_Chi_Minh"),
                Availability.Status.ACTIVE);
        SchedulingUseCase learner = useCase(store, new SchedulingActor.Actor(LEARNER, Set.of("ROLE_LEARNER"), true));
        Session requested = learner.requestSession(RELATIONSHIP, AVAILABILITY);
        SchedulingUseCase tutor = useCase(store, new SchedulingActor.Actor(TUTOR, Set.of("ROLE_TUTOR"), true));
        tutor.confirmSession(requested.id());
        Session learnerDone = learner.confirmCompletion(requested.id(), true);
        assertThat(learnerDone.reviewEligible()).isFalse();
        Session completed = tutor.confirmCompletion(requested.id(), true);
        assertThat(completed.status()).isEqualTo(Session.Status.COMPLETED);
        assertThat(completed.reviewEligible()).isTrue();
    }

    @Test
    void reviewEvidenceCountsOnlyCompletedSessionsForOneRelationship() {
        MemoryStore store = new MemoryStore();
        store.sessions.add(session(RELATIONSHIP, LEARNER, TUTOR, Session.Status.COMPLETED));
        store.sessions.add(session(RELATIONSHIP, LEARNER, TUTOR, Session.Status.CONFIRMED));
        store.sessions.add(session(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Session.Status.COMPLETED));
        SchedulingUseCase useCase = useCase(store, new SchedulingActor.Actor(LEARNER, Set.of("ROLE_LEARNER"), true));

        var evidence = useCase.reviewEligibility(RELATIONSHIP);

        assertThat(evidence.learningRelationshipId()).isEqualTo(RELATIONSHIP);
        assertThat(evidence.learnerUserId()).isEqualTo(LEARNER);
        assertThat(evidence.tutorUserId()).isEqualTo(TUTOR);
        assertThat(evidence.completedSessionCount()).isEqualTo(1);
    }

    @Test
    void reviewEvidenceRequiresAuthentication() {
        SchedulingUseCase useCase = useCase(new MemoryStore(), null);

        assertThatThrownBy(() -> useCase.reviewEligibility(RELATIONSHIP))
                .isInstanceOf(SchedulingFailure.class)
                .extracting(e -> ((SchedulingFailure) e).kind())
                .isEqualTo(SchedulingFailure.Kind.UNAUTHENTICATED);
    }

    @Test
    void reviewEvidenceIsForbiddenForAnotherRelationshipParticipant() {
        MemoryStore store = new MemoryStore();
        store.sessions.add(session(RELATIONSHIP, LEARNER, TUTOR, Session.Status.COMPLETED));
        SchedulingUseCase useCase = useCase(store, new SchedulingActor.Actor(TUTOR, Set.of("ROLE_TUTOR"), true));

        assertThatThrownBy(() -> useCase.reviewEligibility(RELATIONSHIP))
                .isInstanceOf(SchedulingFailure.class)
                .extracting(e -> ((SchedulingFailure) e).kind())
                .isEqualTo(SchedulingFailure.Kind.FORBIDDEN);
    }

    @Test
    void reviewEvidenceRejectsRelationshipsWithConflictingParticipants() {
        MemoryStore store = new MemoryStore();
        store.sessions.add(session(RELATIONSHIP, LEARNER, TUTOR, Session.Status.COMPLETED));
        store.sessions.add(session(RELATIONSHIP, UUID.randomUUID(), TUTOR, Session.Status.COMPLETED));
        SchedulingUseCase useCase = useCase(store, new SchedulingActor.Actor(LEARNER, Set.of("ROLE_LEARNER"), true));

        assertThatThrownBy(() -> useCase.reviewEligibility(RELATIONSHIP))
                .isInstanceOf(SchedulingFailure.class)
                .extracting(e -> ((SchedulingFailure) e).kind())
                .isEqualTo(SchedulingFailure.Kind.CONFLICT);
    }

    private static Session session(UUID relationship, UUID learner, UUID tutor, Session.Status status) {
        return new Session(
                UUID.randomUUID(),
                relationship,
                UUID.randomUUID(),
                learner,
                tutor,
                NOW,
                NOW.plusSeconds(3600),
                ZoneId.of("UTC"),
                status,
                status == Session.Status.COMPLETED,
                status == Session.Status.COMPLETED,
                null,
                null,
                null,
                NOW,
                NOW);
    }

    @Test
    void pagedReadsForwardScopeAndOffsetAndRejectUnboundedRequests() {
        SchedulingStore store = org.mockito.Mockito.mock(SchedulingStore.class);
        SchedulingUseCase useCase = new SchedulingUseCase(
                store,
                org.mockito.Mockito.mock(LearningRelationshipVerifier.class),
                () -> new SchedulingActor.Actor(LEARNER, Set.of("ROLE_LEARNER"), true),
                org.mockito.Mockito.mock(SchedulingEvents.class),
                UUID::randomUUID,
                Clock.fixed(NOW, ZoneId.of("UTC")));

        useCase.listAvailability(TUTOR, 2, 20);
        useCase.listSessions(1, 50);
        assertThatThrownBy(() -> useCase.listAvailability(TUTOR, -1, 20)).isInstanceOf(SchedulingFailure.class);
        assertThatThrownBy(() -> useCase.listSessions(0, 51)).isInstanceOf(SchedulingFailure.class);

        org.mockito.Mockito.verify(store).listAvailability(TUTOR, 20, 40L);
        org.mockito.Mockito.verify(store).listSessions(LEARNER, 50, 50L);
        org.mockito.Mockito.verifyNoMoreInteractions(store);
    }

    private static SchedulingUseCase useCase(MemoryStore store, SchedulingActor.Actor actor) {
        return new SchedulingUseCase(
                store,
                id -> new LearningRelationshipVerifier.Evidence(id, LEARNER, TUTOR, true),
                () -> actor,
                new SchedulingEvents() {
                    public void availabilityPublished(Availability availability) {}

                    public void sessionChanged(Session session) {}
                },
                () -> UUID.randomUUID(),
                Clock.fixed(NOW, ZoneId.of("UTC")));
    }

    private static final class MemoryStore implements SchedulingStore {
        Availability availability;
        Session session;
        final List<Session> sessions = new ArrayList<>();

        public List<RelationshipSessionSummary> summarizeRelationship(UUID relationshipId) {
            Map<List<UUID>, List<Session>> grouped = sessions.stream()
                    .filter(session -> relationshipId.equals(session.relationshipId()))
                    .collect(Collectors.groupingBy(session -> List.of(session.learnerUserId(), session.tutorUserId())));
            return grouped.entrySet().stream()
                    .map(entry -> new RelationshipSessionSummary(
                            entry.getKey().get(0),
                            entry.getKey().get(1),
                            entry.getValue().stream()
                                    .filter(Session::reviewEligible)
                                    .count()))
                    .toList();
        }

        public void insertAvailability(Availability value) {
            availability = value;
        }

        public Optional<Availability> findAvailability(UUID id) {
            return Optional.ofNullable(availability);
        }

        public Optional<Availability> lockAvailability(UUID id) {
            return Optional.ofNullable(availability);
        }

        public List<Availability> listAvailability(UUID tutorUserId) {
            return availability == null || availability.status() != Availability.Status.ACTIVE
                    ? List.of()
                    : List.of(availability);
        }

        public List<Availability> listAvailability(UUID tutorUserId, int size, long offset) {
            return listAvailability(tutorUserId).stream()
                    .skip(offset)
                    .limit(size)
                    .toList();
        }

        public long advanceAvailabilityRevision(UUID tutorUserId) {
            return 1L;
        }

        public void cancelAvailability(UUID id) {
            availability = availability.cancel();
        }

        public void insertSession(Session value) {
            session = value;
            sessions.add(value);
        }

        public Optional<Session> findSession(UUID id) {
            return Optional.ofNullable(session);
        }

        public Optional<Session> lockSession(UUID id) {
            return Optional.ofNullable(session);
        }

        public List<Session> listSessions(UUID userId, int size, long offset) {
            return sessions.stream().skip(offset).limit(size).toList();
        }

        public void updateSession(Session value) {
            session = value;
            sessions.set(sessions.size() - 1, value);
        }
    }
}
