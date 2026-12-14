package com.tutornet.aimatching.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class MatchingEvaluator {
    private MatchingEvaluator() {}

    public static List<MatchingCandidate> filterEligible(
            MatchingCriteria criteria, List<MatchingCandidate> candidates) {
        if (criteria == null || candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        List<MatchingCandidate> eligible = new ArrayList<>();
        for (MatchingCandidate candidate : candidates) {
            if (isEligible(candidate, criteria)) {
                eligible.add(candidate);
            }
        }
        return List.copyOf(eligible);
    }

    public static List<EligibleMatch> rankAndLimit(
            MatchingCriteria criteria,
            List<MatchingCandidate> eligibleCandidates,
            Optional<Set<UUID>> following,
            int limit) {
        return rankAndLimit(criteria, eligibleCandidates, following, Map.of(), limit);
    }

    public static List<EligibleMatch> rankAndLimit(
            MatchingCriteria criteria,
            List<MatchingCandidate> eligibleCandidates,
            Optional<Set<UUID>> following,
            Map<String, Integer> modelPositions,
            int limit) {
        if (criteria == null || eligibleCandidates == null || eligibleCandidates.isEmpty() || limit <= 0) {
            return List.of();
        }
        Optional<Set<UUID>> safeFollowing = following == null ? Optional.empty() : following;
        Set<UUID> followingIds = safeFollowing.orElseGet(Set::of);
        List<MatchingCandidate> sorted = new ArrayList<>(eligibleCandidates);
        sorted.sort(Comparator.<MatchingCandidate, Integer>comparing(
                        candidate -> modelPositions.getOrDefault(candidate.tutorId(), Integer.MAX_VALUE))
                .thenComparingInt(candidate -> followed(candidate.tutorId(), followingIds) ? 0 : 1)
                .thenComparing(MatchingCandidate::tutorId));
        List<MatchingReason> sharedReasons = reasons(criteria);
        List<EligibleMatch> matches = new ArrayList<>(Math.min(limit, sorted.size()));
        int count = Math.min(limit, sorted.size());
        for (int i = 0; i < count; i++) {
            String tutorId = sorted.get(i).tutorId();
            List<String> rankKey = new ArrayList<>(List.of("subject-grade", "delivery-mode"));
            if (modelPositions.containsKey(tutorId)) {
                rankKey.add(String.format(Locale.ROOT, "e5-position-%02d", modelPositions.get(tutorId)));
            }
            if (safeFollowing.isPresent()) {
                rankKey.add("secondary-signal");
                rankKey.add(followed(tutorId, followingIds) ? "priority-0" : "priority-1");
            }
            rankKey.add(tutorId);
            matches.add(new EligibleMatch(tutorId, "ELIGIBLE", sharedReasons, rankKey));
        }
        return List.copyOf(matches);
    }

    public static boolean isEligible(MatchingCandidate candidate, MatchingCriteria criteria) {
        if (candidate == null || criteria == null || candidate.tutorId().isBlank()) {
            return false;
        }
        boolean capabilityMatched = false;
        for (TutorCapability capability : candidate.capabilities()) {
            if (criteria.subjectId().equals(capability.subjectId())
                    && capability.gradeIds().contains(criteria.gradeId())) {
                capabilityMatched = true;
                break;
            }
        }
        if (!capabilityMatched) {
            return false;
        }
        if (criteria.deliveryMode() == DeliveryMode.BOTH) {
            if (!candidate.modes().contains(DeliveryMode.ONLINE.name())
                    && !candidate.modes().contains(DeliveryMode.OFFLINE.name())) {
                return false;
            }
        } else if (!candidate.modes().contains(criteria.deliveryMode().name())) {
            return false;
        }
        return true;
    }

    public static Optional<UUID> canonicalUuid(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            UUID id = UUID.fromString(value);
            return id.toString().equals(value) ? Optional.of(id) : Optional.empty();
        } catch (RuntimeException invalidId) {
            return Optional.empty();
        }
    }

    private static boolean followed(String tutorId, Set<UUID> followingIds) {
        return canonicalUuid(tutorId).map(followingIds::contains).orElse(false);
    }

    private static List<MatchingReason> reasons(MatchingCriteria criteria) {
        List<MatchingReason> reasons = new ArrayList<>();
        reasons.add(new MatchingReason("PUBLIC_PROFILE", "Search returned a visible tutor profile"));
        reasons.add(new MatchingReason("SUBJECT_GRADE", "Search capability matches subjectId and gradeId"));
        if (criteria.deliveryMode() != DeliveryMode.BOTH) {
            reasons.add(new MatchingReason("DELIVERY_MODE", "Search profile mode matches the opportunity"));
        }
        return List.copyOf(reasons);
    }
}
