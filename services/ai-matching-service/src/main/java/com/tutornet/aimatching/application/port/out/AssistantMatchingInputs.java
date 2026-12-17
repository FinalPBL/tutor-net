package com.tutornet.aimatching.application.port.out;

import com.tutornet.aimatching.application.port.in.AssistantOpportunityChoice;
import com.tutornet.aimatching.domain.MatchingCandidate;
import com.tutornet.aimatching.domain.MatchingCriteria;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface AssistantMatchingInputs {
    AuthenticatedLearner requireAuthenticatedLearner();

    OpportunitySnapshot fetchOpportunity(UUID opportunityId);

    List<AssistantOpportunityChoice> fetchMyOpportunities();

    SearchTutorPage searchTutors(MatchingCriteria criteria);

    Optional<Set<UUID>> followingForAuthenticatedLearner();

    default boolean modelRankingEnabled() {
        return false;
    }

    default Optional<MatchingInputs.ModelOrder> rankEligibleBios(
            String opportunityTitle, MatchingCriteria criteria, Map<String, String> eligibleBios) {
        return Optional.empty();
    }

    record AuthenticatedLearner(UUID userId) {
        public AuthenticatedLearner {
            Objects.requireNonNull(userId, "userId must not be null");
        }
    }

    record OpportunitySnapshot(
            UUID id,
            String learnerUserId,
            String status,
            String subjectId,
            String gradeId,
            String teachingMode,
            boolean hasTimePreferences,
            boolean hasFeeAmount,
            String title) {
        public OpportunitySnapshot(
                UUID id,
                String learnerUserId,
                String status,
                String subjectId,
                String gradeId,
                String teachingMode,
                boolean hasTimePreferences,
                boolean hasFeeAmount) {
            this(id, learnerUserId, status, subjectId, gradeId, teachingMode, hasTimePreferences, hasFeeAmount, "");
        }

        public OpportunitySnapshot {
            title = title == null ? "" : title;
            learnerUserId = learnerUserId == null ? "" : learnerUserId;
            status = status == null ? "" : status;
            subjectId = subjectId == null ? "" : subjectId;
            gradeId = gradeId == null ? "" : gradeId;
            teachingMode = teachingMode == null ? "" : teachingMode;
        }
    }

    record SearchTutorPage(List<MatchingCandidate> candidates, boolean hasNext, Map<String, String> publicBios) {
        public SearchTutorPage(List<MatchingCandidate> candidates, boolean hasNext) {
            this(candidates, hasNext, Map.of());
        }

        public SearchTutorPage {
            candidates = candidates == null ? List.of() : List.copyOf(candidates);
            publicBios = Map.copyOf(publicBios);
        }
    }
}
