package com.tutornet.marketplace.adapter.out.persistence;

import com.tutornet.marketplace.application.port.out.SavedApplicantRepositoryPort;
import com.tutornet.marketplace.domain.SavedApplicant;
import com.tutornet.marketplace.domain.TutorOffer;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

@Component
public class SavedApplicantPersistenceAdapter implements SavedApplicantRepositoryPort {

    private static final RowMapper<SavedApplicant> ROW_MAPPER = SavedApplicantPersistenceAdapter::toDomain;

    private final JdbcTemplate jdbc;

    public SavedApplicantPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<SavedApplicant> findByLearnerAndOpportunity(
            UUID learnerUserId, UUID opportunityId, int page, int size) {
        return jdbc.query(
                "SELECT o.id AS offer_id, o.opportunity_id, o.tutor_user_id, o.message, o.status, "
                        + "o.created_at, o.updated_at, s.saved_at "
                        + "FROM learner_saved_offers s "
                        + "JOIN tutor_offers o ON o.id = s.offer_id "
                        + "JOIN tutoring_opportunities p ON p.id = o.opportunity_id "
                        + "WHERE s.learner_user_id = ? AND p.learner_user_id = ? AND o.opportunity_id = ? "
                        + "ORDER BY s.saved_at DESC, o.id DESC LIMIT ? OFFSET ?",
                ROW_MAPPER,
                learnerUserId,
                learnerUserId,
                opportunityId,
                size,
                (long) page * size);
    }

    @Override
    public Set<UUID> findSavedOfferIds(UUID learnerUserId, Collection<UUID> offerIds) {
        if (offerIds.isEmpty()) return Set.of();
        String placeholders = offerIds.stream().map(ignored -> "?").collect(Collectors.joining(", "));
        List<Object> parameters = new ArrayList<>(offerIds.size() + 1);
        parameters.add(learnerUserId);
        parameters.addAll(offerIds);
        return Set.copyOf(jdbc.queryForList(
                "SELECT offer_id FROM learner_saved_offers WHERE learner_user_id = ? AND offer_id IN (" + placeholders
                        + ")",
                UUID.class,
                parameters.toArray()));
    }

    @Override
    public void save(UUID learnerUserId, UUID offerId, Instant savedAt) {
        jdbc.update(
                "INSERT INTO learner_saved_offers (learner_user_id, offer_id, saved_at) "
                        + "VALUES (?, ?, ?) ON CONFLICT (learner_user_id, offer_id) DO NOTHING",
                learnerUserId,
                offerId,
                Timestamp.from(savedAt));
    }

    @Override
    public void delete(UUID learnerUserId, UUID offerId) {
        jdbc.update(
                "DELETE FROM learner_saved_offers WHERE learner_user_id = ? AND offer_id = ?", learnerUserId, offerId);
    }

    private static SavedApplicant toDomain(ResultSet rs, int rowNumber) throws SQLException {
        TutorOffer offer = new TutorOffer(
                rs.getObject("offer_id", UUID.class),
                rs.getObject("opportunity_id", UUID.class),
                rs.getObject("tutor_user_id", UUID.class),
                rs.getString("message"),
                TutorOffer.Status.valueOf(rs.getString("status")),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
        return new SavedApplicant(offer, rs.getTimestamp("saved_at").toInstant());
    }
}
