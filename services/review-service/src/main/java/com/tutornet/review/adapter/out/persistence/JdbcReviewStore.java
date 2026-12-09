package com.tutornet.review.adapter.out.persistence;

import static com.tutornet.review.domain.ReviewFailure.Kind.DUPLICATE;

import com.tutornet.review.application.port.out.ReviewStore;
import com.tutornet.review.domain.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcReviewStore implements ReviewStore {
    private final JdbcTemplate jdbc;

    public JdbcReviewStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<Review> MAPPER = (r, n) -> new Review(
            r.getObject("id", UUID.class),
            r.getObject("learning_relationship_id", UUID.class),
            r.getObject("learner_user_id", UUID.class),
            r.getObject("tutor_user_id", UUID.class),
            r.getInt("rating"),
            r.getString("comment"),
            Review.Status.valueOf(r.getString("status")),
            r.getTimestamp("created_at").toInstant(),
            r.getTimestamp("updated_at").toInstant());

    public Reputation insertAndSummarize(Review r) {
        // Serialize writers for this tutor, including the first review. Recalculate from exact ratings,
        // never from a previously rounded average. The caller owns the transaction.
        jdbc.update(
                "INSERT INTO tutor_reputation_summaries(tutor_user_id,average_rating,review_count,updated_at) VALUES (?,0,0,?) ON CONFLICT DO NOTHING",
                r.tutorUserId(),
                Timestamp.from(r.createdAt()));
        jdbc.queryForObject(
                "SELECT tutor_user_id FROM tutor_reputation_summaries WHERE tutor_user_id=? FOR UPDATE",
                UUID.class,
                r.tutorUserId());
        int inserted = jdbc.update(
                "INSERT INTO reviews(id,learning_relationship_id,learner_user_id,tutor_user_id,rating,comment,status,created_at,updated_at) VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT (learning_relationship_id) DO NOTHING",
                r.id(),
                r.learningRelationshipId(),
                r.learnerUserId(),
                r.tutorUserId(),
                r.rating(),
                r.comment(),
                r.status().name(),
                Timestamp.from(r.createdAt()),
                Timestamp.from(r.updatedAt()));
        if (inserted == 0) throw new ReviewFailure(DUPLICATE, "A review already exists for this relationship");
        jdbc.update(
                "UPDATE tutor_reputation_summaries SET average_rating=(SELECT round(avg(rating),2) FROM reviews WHERE tutor_user_id=?), review_count=(SELECT count(*) FROM reviews WHERE tutor_user_id=?),updated_at=? WHERE tutor_user_id=?",
                r.tutorUserId(),
                r.tutorUserId(),
                Timestamp.from(r.updatedAt()),
                r.tutorUserId());
        return reputation(r.tutorUserId()).orElseThrow();
    }

    public Optional<Review> find(UUID id) {
        return jdbc.query("SELECT * FROM reviews WHERE id=?", MAPPER, id).stream()
                .findFirst();
    }

    public Optional<Review> lock(UUID id) {
        return jdbc.query("SELECT * FROM reviews WHERE id=? FOR UPDATE", MAPPER, id).stream()
                .findFirst();
    }

    public void setStatus(Review r) {
        jdbc.update(
                "UPDATE reviews SET status=?,updated_at=? WHERE id=?",
                r.status().name(),
                Timestamp.from(r.updatedAt()),
                r.id());
    }

    public List<Review> list(UUID tutorId, int page, int size) {
        return jdbc.query(
                "SELECT * FROM reviews WHERE tutor_user_id=? ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
                MAPPER,
                tutorId,
                size,
                (long) page * size);
    }

    public List<Review> listPage(UUID tutorId, int page, int size) {
        return jdbc.query(
                "SELECT * FROM reviews WHERE tutor_user_id=? ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
                MAPPER,
                tutorId,
                size + 1,
                (long) page * size);
    }

    public Optional<Reputation> reputation(UUID id) {
        return jdbc
                .query(
                        "SELECT * FROM tutor_reputation_summaries WHERE tutor_user_id=?",
                        (r, n) -> new Reputation(
                                r.getObject("tutor_user_id", UUID.class),
                                r.getBigDecimal("average_rating"),
                                r.getInt("review_count"),
                                r.getTimestamp("updated_at").toInstant()),
                        id)
                .stream()
                .findFirst();
    }

    @Override
    public long advanceReputationRevision(UUID tutorId) {
        return jdbc.queryForObject(
                "UPDATE tutor_reputation_summaries SET search_revision = search_revision + 1 WHERE tutor_user_id=? RETURNING search_revision",
                Long.class,
                tutorId);
    }
}
