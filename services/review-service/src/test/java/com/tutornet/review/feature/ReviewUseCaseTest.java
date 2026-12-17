package com.tutornet.review.feature;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.tutornet.review.application.port.out.*;
import com.tutornet.review.application.usecase.ReviewUseCase;
import com.tutornet.review.domain.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;

class ReviewUseCaseTest {
    ReviewStore store = mock(ReviewStore.class);
    ReviewEligibility eligibility = mock(ReviewEligibility.class);
    ReviewActor actors = mock(ReviewActor.class);
    ReviewEvents events = mock(ReviewEvents.class);
    UUID learner = UUID.randomUUID(),
            tutor = UUID.randomUUID(),
            relationship = UUID.randomUUID(),
            id = UUID.randomUUID();
    Instant now = Instant.parse("2026-11-25T00:00:00Z");
    ReviewUseCase service =
            new ReviewUseCase(store, eligibility, actors, events, () -> id, Clock.fixed(now, ZoneOffset.UTC));

    @BeforeEach
    void setup() {
        when(actors.current()).thenReturn(new ReviewActor.Actor(learner, false));
        when(eligibility.verify(relationship))
                .thenReturn(new ReviewEligibility.Evidence(relationship, learner, tutor, 1));
    }

    Review review(Review.Status status) {
        return new Review(id, relationship, learner, tutor, 5, "private comment", status, now, now);
    }

    @Test
    void createsFromVerifiedIdentityAndEmitsSummary() {
        var summary = new Reputation(tutor, new BigDecimal("5.00"), 1, now);
        when(store.insertAndSummarize(any())).thenReturn(summary);
        when(store.advanceReputationRevision(tutor)).thenReturn(4L);
        var result = service.create(relationship, 5, "good");
        assertThat(result.learnerUserId()).isEqualTo(learner);
        assertThat(result.tutorUserId()).isEqualTo(tutor);
        assertThat(result.status()).isEqualTo(Review.Status.VISIBLE);
        verify(events).created(result, summary);
        verify(events).reputationSnapshot(tutor, summary, 4L);
    }

    @Test
    void deniesMissingCompletion() {
        when(eligibility.verify(relationship))
                .thenReturn(new ReviewEligibility.Evidence(relationship, learner, tutor, 0));
        assertThatThrownBy(() -> service.create(relationship, 5, null)).isInstanceOf(ReviewFailure.class);
        verifyNoInteractions(store, events);
    }

    @Test
    void deniesAnotherLearnerAndSelfReview() {
        when(actors.current()).thenReturn(new ReviewActor.Actor(tutor, false));
        assertThatThrownBy(() -> service.create(relationship, 5, null)).isInstanceOf(ReviewFailure.class);
        when(actors.current()).thenReturn(new ReviewActor.Actor(learner, false));
        when(eligibility.verify(relationship))
                .thenReturn(new ReviewEligibility.Evidence(relationship, learner, learner, 2));
        assertThatThrownBy(() -> service.create(relationship, 5, null)).isInstanceOf(ReviewFailure.class);
        verifyNoInteractions(store, events);
    }

    @Test
    void rejectsMismatchedOrUnavailableEvidence() {
        when(eligibility.verify(relationship))
                .thenReturn(new ReviewEligibility.Evidence(UUID.randomUUID(), learner, tutor, 1));
        assertThatThrownBy(() -> service.create(relationship, 5, null)).isInstanceOf(ReviewFailure.class);
        when(eligibility.verify(relationship)).thenReturn(null);
        assertThatThrownBy(() -> service.create(relationship, 5, null)).isInstanceOf(ReviewFailure.class);
        verifyNoInteractions(store, events);
    }

    @Test
    void rejectsInvalidInputBeforeRemoteCall() {
        for (int rating : new int[] {0, 6})
            assertThatThrownBy(() -> service.create(relationship, rating, null)).isInstanceOf(ReviewFailure.class);
        assertThatThrownBy(() -> service.create(relationship, 5, "x".repeat(10001)))
                .isInstanceOf(ReviewFailure.class);
        verifyNoInteractions(eligibility, store, events);
    }

    @Test
    void deniesAnonymousAndNonAdmin() {
        assertThatThrownBy(() -> service.moderate(id, Review.Status.HIDDEN)).isInstanceOf(ReviewFailure.class);
        when(actors.current()).thenReturn(new ReviewActor.Actor(null, false));
        assertThatThrownBy(() -> service.get(id)).isInstanceOf(ReviewFailure.class);
        verifyNoInteractions(store, events);
    }

    @Test
    void moderationNeverChangesSummaryAndRepeatedStatusDoesNotEmit() {
        when(actors.current()).thenReturn(new ReviewActor.Actor(learner, true));
        when(store.lock(id)).thenReturn(Optional.of(review(Review.Status.VISIBLE)));
        assertThat(service.moderate(id, Review.Status.HIDDEN).comment()).isNull();
        verify(events).moderated(any());
        verify(store, never()).insertAndSummarize(any());
        when(store.lock(id)).thenReturn(Optional.of(review(Review.Status.HIDDEN)));
        service.moderate(id, Review.Status.HIDDEN);
        verifyNoMoreInteractions(events);
        assertThat(service.moderate(id, Review.Status.VISIBLE).comment()).isEqualTo("private comment");
    }

    @Test
    void hiddenCommentNeverLeaksThroughReads() {
        when(store.find(id)).thenReturn(Optional.of(review(Review.Status.HIDDEN)));
        when(store.list(tutor, 0, 20)).thenReturn(List.of(review(Review.Status.HIDDEN)));
        assertThat(service.get(id).comment()).isNull();
        assertThat(service.list(tutor, 0, 20).getFirst().comment()).isNull();
    }

    @Test
    void secondReviewPageKeepsRequestedOffsetAndDetectsContinuation() {
        var ordered = java.util.stream.IntStream.range(0, 5)
                .mapToObj(i -> new Review(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        learner,
                        tutor,
                        5 - i,
                        null,
                        Review.Status.VISIBLE,
                        now.minusSeconds(i),
                        now.minusSeconds(i)))
                .toList();
        when(store.listPage(tutor, 1, 2)).thenReturn(ordered.subList(2, 5));

        var page = service.listPage(tutor, 1, 2);

        assertThat(page.items()).containsExactly(ordered.get(2), ordered.get(3));
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.hasNext()).isTrue();
        verify(store).listPage(tutor, 1, 2);
    }

    @Test
    void handlesMissingReviewsUnratedTutorsAndPagination() {
        assertThatThrownBy(() -> service.get(id)).isInstanceOf(ReviewFailure.class);
        assertThat(service.reputation(tutor).reviewCount()).isZero();
        assertThat(service.reputation(tutor).averageRating()).isNull();
        assertThatThrownBy(() -> service.list(tutor, -1, 20)).isInstanceOf(ReviewFailure.class);
        assertThatThrownBy(() -> service.list(tutor, 0, 101)).isInstanceOf(ReviewFailure.class);
        when(actors.current()).thenReturn(new ReviewActor.Actor(learner, true));
        assertThatThrownBy(() -> service.moderate(id, Review.Status.VISIBLE)).isInstanceOf(ReviewFailure.class);
        assertThatThrownBy(() -> service.moderate(id, null)).isInstanceOf(ReviewFailure.class);
    }
}
