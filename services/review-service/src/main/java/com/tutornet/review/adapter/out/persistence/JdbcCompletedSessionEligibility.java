package com.tutornet.review.adapter.out.persistence;

import com.tutornet.review.application.port.out.CompletedSessionProjection;
import com.tutornet.review.application.port.out.ReviewEligibility;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCompletedSessionEligibility implements ReviewEligibility, CompletedSessionProjection {
    private final JdbcTemplate jdbc;

    public JdbcCompletedSessionEligibility(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void recordCompletedSession(
            UUID sessionId,
            UUID relationshipId,
            UUID learnerId,
            UUID tutorId,
            java.time.Instant completedAt,
            int eventVersion) {
        jdbc.update(
                """
                INSERT INTO review_completed_sessions(session_id, learning_relationship_id, learner_user_id,
                    tutor_user_id, completed_at, event_version) VALUES (?,?,?,?,?,?)
                ON CONFLICT (session_id) DO UPDATE SET learning_relationship_id=EXCLUDED.learning_relationship_id,
                    learner_user_id=EXCLUDED.learner_user_id, tutor_user_id=EXCLUDED.tutor_user_id,
                    completed_at=EXCLUDED.completed_at, event_version=EXCLUDED.event_version
                WHERE review_completed_sessions.event_version <= EXCLUDED.event_version
                """, sessionId, relationshipId, learnerId, tutorId, java.sql.Timestamp.from(completedAt), eventVersion);
    }

    @Override
    public Evidence verify(UUID relationshipId) {
        return jdbc.query(
                """
                SELECT learning_relationship_id, learner_user_id, tutor_user_id, COUNT(*) AS completed_count
                FROM review_completed_sessions WHERE learning_relationship_id=?
                GROUP BY learning_relationship_id, learner_user_id, tutor_user_id
                """,
                rs -> rs.next()
                        ? new Evidence(
                                rs.getObject("learning_relationship_id", UUID.class),
                                rs.getObject("learner_user_id", UUID.class),
                                rs.getObject("tutor_user_id", UUID.class),
                                rs.getLong("completed_count"))
                        : null,
                relationshipId);
    }
}
