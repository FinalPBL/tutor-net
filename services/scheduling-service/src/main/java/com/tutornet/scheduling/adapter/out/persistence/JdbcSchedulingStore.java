package com.tutornet.scheduling.adapter.out.persistence;

import com.tutornet.scheduling.application.port.out.SchedulingStore;
import com.tutornet.scheduling.domain.Availability;
import com.tutornet.scheduling.domain.Session;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSchedulingStore implements SchedulingStore {
    private final JdbcTemplate jdbc;

    public JdbcSchedulingStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<SchedulingStore.RelationshipSessionSummary> summarizeRelationship(UUID relationshipId) {
        return jdbc.query(
                "SELECT learner_user_id, tutor_user_id, "
                        + "COUNT(*) FILTER (WHERE status='COMPLETED') AS completed_session_count "
                        + "FROM scheduling_sessions WHERE relationship_id=? "
                        + "GROUP BY learner_user_id,tutor_user_id ORDER BY learner_user_id,tutor_user_id",
                (r, n) -> new SchedulingStore.RelationshipSessionSummary(
                        r.getObject("learner_user_id", UUID.class),
                        r.getObject("tutor_user_id", UUID.class),
                        r.getLong("completed_session_count")),
                relationshipId);
    }

    private static final RowMapper<Availability> AVAILABILITY = (r, n) -> new Availability(
            r.getObject("id", UUID.class),
            r.getObject("tutor_user_id", UUID.class),
            r.getTimestamp("starts_at").toInstant(),
            r.getTimestamp("ends_at").toInstant(),
            java.time.ZoneId.of(r.getString("time_zone")),
            Availability.Status.valueOf(r.getString("status")));

    private static final RowMapper<Session> SESSION = (r, n) -> new Session(
            r.getObject("id", UUID.class),
            r.getObject("relationship_id", UUID.class),
            r.getObject("availability_id", UUID.class),
            r.getObject("learner_user_id", UUID.class),
            r.getObject("tutor_user_id", UUID.class),
            r.getTimestamp("starts_at").toInstant(),
            r.getTimestamp("ends_at").toInstant(),
            java.time.ZoneId.of(r.getString("time_zone")),
            Session.Status.valueOf(r.getString("status")),
            r.getBoolean("learner_completed"),
            r.getBoolean("tutor_completed"),
            r.getObject("cancellation_actor_id", UUID.class),
            timestamp(r, "cancelled_at"),
            r.getString("cancellation_reason"),
            r.getTimestamp("created_at").toInstant(),
            r.getTimestamp("updated_at").toInstant());

    @Override
    public void insertAvailability(Availability a) {
        jdbc.update(
                "INSERT INTO scheduling_availability(id,tutor_user_id,starts_at,ends_at,time_zone,status) VALUES (?,?,?,?,?,?)",
                a.id(),
                a.tutorUserId(),
                Timestamp.from(a.startsAt()),
                Timestamp.from(a.endsAt()),
                a.timeZone().getId(),
                a.status().name());
    }

    @Override
    public Optional<Availability> findAvailability(UUID id) {
        return jdbc.query("SELECT * FROM scheduling_availability WHERE id=?", AVAILABILITY, id).stream()
                .findFirst();
    }

    @Override
    public Optional<Availability> lockAvailability(UUID id) {
        return jdbc.query("SELECT * FROM scheduling_availability WHERE id=? FOR UPDATE", AVAILABILITY, id).stream()
                .findFirst();
    }

    @Override
    public List<Availability> listAvailability(UUID tutorUserId) {
        return jdbc.query(
                "SELECT * FROM scheduling_availability WHERE tutor_user_id=? AND status='ACTIVE' ORDER BY starts_at,id",
                AVAILABILITY,
                tutorUserId);
    }

    @Override
    public List<Availability> listAvailability(UUID tutorUserId, int size, long offset) {
        return jdbc.query(
                "SELECT * FROM scheduling_availability WHERE tutor_user_id=? AND status='ACTIVE' "
                        + "ORDER BY starts_at,id LIMIT ? OFFSET ?",
                AVAILABILITY,
                tutorUserId,
                size,
                offset);
    }

    @Override
    public long advanceAvailabilityRevision(UUID tutorUserId) {
        return jdbc.queryForObject(
                "INSERT INTO scheduling_search_revisions(tutor_user_id,revision) VALUES (?,1) "
                        + "ON CONFLICT (tutor_user_id) DO UPDATE SET revision=scheduling_search_revisions.revision+1 "
                        + "RETURNING revision",
                Long.class,
                tutorUserId);
    }

    @Override
    public void cancelAvailability(UUID id) {
        jdbc.update("UPDATE scheduling_availability SET status='CANCELLED' WHERE id=?", id);
    }

    @Override
    public void insertSession(Session s) {
        jdbc.update(
                "INSERT INTO scheduling_sessions(id,relationship_id,availability_id,learner_user_id,tutor_user_id,starts_at,ends_at,time_zone,status,learner_completed,tutor_completed,cancellation_actor_id,cancelled_at,cancellation_reason,created_at,updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                s.id(),
                s.relationshipId(),
                s.availabilityId(),
                s.learnerUserId(),
                s.tutorUserId(),
                Timestamp.from(s.startsAt()),
                Timestamp.from(s.endsAt()),
                s.timeZone().getId(),
                s.status().name(),
                s.learnerCompleted(),
                s.tutorCompleted(),
                s.cancellationActorId(),
                s.cancelledAt() == null ? null : Timestamp.from(s.cancelledAt()),
                s.cancellationReason(),
                Timestamp.from(s.createdAt()),
                Timestamp.from(s.updatedAt()));
    }

    @Override
    public Optional<Session> findSession(UUID id) {
        return jdbc.query("SELECT * FROM scheduling_sessions WHERE id=?", SESSION, id).stream()
                .findFirst();
    }

    @Override
    public Optional<Session> lockSession(UUID id) {
        return jdbc.query("SELECT * FROM scheduling_sessions WHERE id=? FOR UPDATE", SESSION, id).stream()
                .findFirst();
    }

    @Override
    public List<Session> listSessions(UUID userId, int size, long offset) {
        return jdbc.query(
                "SELECT * FROM scheduling_sessions WHERE learner_user_id=? OR tutor_user_id=? "
                        + "ORDER BY starts_at,id LIMIT ? OFFSET ?",
                SESSION,
                userId,
                userId,
                size,
                offset);
    }

    @Override
    public void updateSession(Session s) {
        jdbc.update(
                "UPDATE scheduling_sessions SET status=?,learner_completed=?,tutor_completed=?,cancellation_actor_id=?,cancelled_at=?,cancellation_reason=?,updated_at=? WHERE id=?",
                s.status().name(),
                s.learnerCompleted(),
                s.tutorCompleted(),
                s.cancellationActorId(),
                s.cancelledAt() == null ? null : Timestamp.from(s.cancelledAt()),
                s.cancellationReason(),
                Timestamp.from(s.updatedAt()),
                s.id());
    }

    private static java.time.Instant timestamp(java.sql.ResultSet r, String column) throws java.sql.SQLException {
        Timestamp value = r.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
