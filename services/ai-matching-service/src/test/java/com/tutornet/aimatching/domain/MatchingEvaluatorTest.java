package com.tutornet.aimatching.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MatchingEvaluatorTest {
    private static final String TUTOR_A = "10000000-0000-0000-0000-000000000001";
    private static final String TUTOR_B = "10000000-0000-0000-0000-000000000002";
    private static final String TUTOR_Z = "10000000-0000-0000-0000-000000000003";

    @Test
    void followsTiesOnlyAfterComparingSemanticPositions() {
        MatchingCriteria criteria = new MatchingCriteria("math", "1", DeliveryMode.ONLINE);
        var candidates = List.of(
                candidate(TUTOR_A, "math", "1", "ONLINE"),
                candidate(TUTOR_Z, "math", "1", "ONLINE"),
                candidate(TUTOR_B, "math", "1", "ONLINE"));
        var matches = MatchingEvaluator.rankAndLimit(
                criteria,
                candidates,
                Optional.of(Set.of(UUID.fromString(TUTOR_B))),
                Map.of(TUTOR_A, 1, TUTOR_B, 1, TUTOR_Z, 0),
                3);
        assertThat(matches).extracting(EligibleMatch::tutorId).containsExactly(TUTOR_Z, TUTOR_B, TUTOR_A);
        assertThat(matches.get(0).rankKey())
                .containsExactly(
                        "subject-grade", "delivery-mode", "e5-position-00", "secondary-signal", "priority-1", TUTOR_Z);
    }

    @Test
    void deliveryModeAllowsNarrowingOnlyAndRejectsLooseningOrIncompatibleModes() {
        assertThat(DeliveryMode.BOTH.canNarrowTo(DeliveryMode.ONLINE)).isTrue();
        assertThat(DeliveryMode.BOTH.canNarrowTo(DeliveryMode.OFFLINE)).isTrue();
        assertThat(DeliveryMode.BOTH.canNarrowTo(DeliveryMode.BOTH)).isTrue();
        assertThat(DeliveryMode.ONLINE.canNarrowTo(DeliveryMode.ONLINE)).isTrue();
        assertThat(DeliveryMode.OFFLINE.canNarrowTo(DeliveryMode.OFFLINE)).isTrue();

        assertThat(DeliveryMode.ONLINE.canNarrowTo(DeliveryMode.BOTH)).isFalse();
        assertThat(DeliveryMode.ONLINE.isLoosening(DeliveryMode.BOTH)).isTrue();
        assertThat(DeliveryMode.OFFLINE.canNarrowTo(DeliveryMode.BOTH)).isFalse();
        assertThat(DeliveryMode.OFFLINE.isLoosening(DeliveryMode.BOTH)).isTrue();
        assertThat(DeliveryMode.ONLINE.canNarrowTo(DeliveryMode.OFFLINE)).isFalse();
        assertThat(DeliveryMode.OFFLINE.canNarrowTo(DeliveryMode.ONLINE)).isFalse();
        assertThat(DeliveryMode.tryParse("HYBRID")).isEmpty();
        assertThat(DeliveryMode.tryParse("online")).isEmpty();
    }

    @Test
    void filtersHardEligibilityAndRanksDeterministicallyWithOptionalFollowingTieBreak() {
        MatchingCriteria criteria = new MatchingCriteria("math", "1", DeliveryMode.ONLINE);
        MatchingCandidate eligibleA = candidate(TUTOR_A, "math", "1", "ONLINE");
        MatchingCandidate eligibleB = candidate(TUTOR_B, "math", "1", "ONLINE");
        MatchingCandidate ineligibleMode = candidate(TUTOR_Z, "math", "1", "OFFLINE");
        MatchingCandidate ineligibleGrade = candidate("10000000-0000-0000-0000-000000000004", "math", "2", "ONLINE");

        List<MatchingCandidate> eligible = MatchingEvaluator.filterEligible(
                criteria, List.of(eligibleB, ineligibleMode, eligibleA, ineligibleGrade));
        assertThat(eligible).extracting(MatchingCandidate::tutorId).containsExactly(TUTOR_B, TUTOR_A);

        List<EligibleMatch> baseline = MatchingEvaluator.rankAndLimit(criteria, eligible, Optional.empty(), 10);
        assertThat(baseline).extracting(EligibleMatch::tutorId).containsExactly(TUTOR_A, TUTOR_B);
        assertThat(baseline.get(0).rankKey()).containsExactly("subject-grade", "delivery-mode", TUTOR_A);

        List<EligibleMatch> withFollowing = MatchingEvaluator.rankAndLimit(
                criteria, eligible, Optional.of(Set.of(UUID.fromString(TUTOR_B), UUID.fromString(TUTOR_Z))), 1);
        assertThat(withFollowing).extracting(EligibleMatch::tutorId).containsExactly(TUTOR_B);
        assertThat(withFollowing.get(0).rankKey())
                .containsExactly("subject-grade", "delivery-mode", "secondary-signal", "priority-0", TUTOR_B);
    }

    @Test
    void bothDeliveryModeAcceptsAnyCandidateModeAndOmitsDeliveryModeReason() {
        MatchingCriteria criteria = new MatchingCriteria("math", "1", DeliveryMode.BOTH);
        MatchingCandidate tutor = candidate(TUTOR_A, "math", "1", "OFFLINE");

        List<MatchingCandidate> eligible = MatchingEvaluator.filterEligible(criteria, List.of(tutor));
        List<EligibleMatch> matches = MatchingEvaluator.rankAndLimit(criteria, eligible, Optional.empty(), 10);

        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).reasons())
                .extracting(MatchingReason::code)
                .containsExactly("PUBLIC_PROFILE", "SUBJECT_GRADE");
    }

    @Test
    void bothDeliveryModeRejectsCandidatesWithoutAnySupportedMode() {
        MatchingCriteria criteria = new MatchingCriteria("math", "1", DeliveryMode.BOTH);
        MatchingCandidate noMode =
                new MatchingCandidate(TUTOR_A, List.of(new TutorCapability("math", List.of("1"))), List.of());
        MatchingCandidate unsupportedMode = candidate(TUTOR_B, "math", "1", "HYBRID");

        List<MatchingCandidate> eligible = MatchingEvaluator.filterEligible(criteria, List.of(noMode, unsupportedMode));

        assertThat(eligible).isEmpty();
    }

    private static MatchingCandidate candidate(String id, String subjectId, String gradeId, String mode) {
        return new MatchingCandidate(id, List.of(new TutorCapability(subjectId, List.of(gradeId))), List.of(mode));
    }
}
