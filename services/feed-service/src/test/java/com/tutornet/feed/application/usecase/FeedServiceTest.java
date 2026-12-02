package com.tutornet.feed.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.tutornet.feed.application.port.in.FeedEvent;
import com.tutornet.feed.application.port.in.FeedItemView;
import com.tutornet.feed.application.port.in.FeedQuery;
import com.tutornet.feed.application.port.out.FeedProjectionPort;
import com.tutornet.feed.application.port.out.FeedQueryPort;
import com.tutornet.feed.application.port.out.ProfileAuthorPort;
import com.tutornet.feed.domain.FeedCursor;
import com.tutornet.feed.domain.FeedItemType;
import com.tutornet.feed.domain.FeedProjection;
import com.tutornet.feed.domain.FeedVisibility;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class FeedServiceTest {
    private static final Instant EVENT_TIME = Instant.parse("2026-11-25T00:00:00Z");
    private final UUID author = UUID.randomUUID();
    private final UUID post = UUID.randomUUID();
    private final FeedQueryPort queries = mock(FeedQueryPort.class);
    private final FeedProjectionPort projections = mock(FeedProjectionPort.class);
    private final ProfileAuthorPort profile = mock(ProfileAuthorPort.class);
    private final FeedService service = new FeedService(queries, projections, Optional.of(profile));

    @Test
    void profileEventStoresAuthorBeforeFirstPostAndPostReusesSnapshot() {
        Instant updated = EVENT_TIME.minusSeconds(2);
        String avatar = "/api/v1/profiles/" + author + "/avatar";
        when(profile.find(author)).thenReturn(Optional.of(new ProfileAuthorPort.Author("Tutor B", avatar, updated)));

        service.consume(event("profile.changed", Map.of("userId", author.toString())));
        when(projections.hasAuthorSnapshot(author)).thenReturn(true);

        service.consume(event(
                "social-content.post.created.v1",
                Map.of(
                        "postId",
                        post,
                        "authorUserId",
                        author,
                        "status",
                        "ACTIVE",
                        "createdAt",
                        EVENT_TIME.toString(),
                        "content",
                        "First lesson",
                        "likeCount",
                        "2",
                        "commentCount",
                        3)));

        var order = inOrder(profile, projections);
        order.verify(profile).find(author);
        order.verify(projections).updateAuthorSnapshot(author, "Tutor B", avatar, updated);
        order.verify(projections).hasAuthorSnapshot(author);
        var item = ArgumentCaptor.forClass(FeedProjection.class);
        order.verify(projections).upsertItem(item.capture());
        verifyNoMoreInteractions(profile);
        assertThat(item.getValue().sourceId()).isEqualTo(post);
        assertThat(item.getValue().visibility()).isEqualTo(FeedVisibility.VISIBLE);
        assertThat(item.getValue().payload())
                .containsEntry("contentPreview", "First lesson")
                .containsEntry("engagement", Map.of("likes", 2L, "comments", 3L));
    }

    @Test
    void firstPostLooksUpMissingSnapshotAndProfileCanClearAvatar() {
        when(profile.find(author)).thenReturn(Optional.of(new ProfileAuthorPort.Author("Tutor B", null, null)));
        service.consume(event(
                "social-content.post.created.v1", Map.of("postId", post, "authorUserId", author, "status", "ACTIVE")));
        verify(projections).updateAuthorSnapshot(author, "Tutor B", null, EVENT_TIME);
        verify(projections).upsertItem(any(FeedProjection.class));
    }

    @Test
    void postWithMissingProfileStillProjectsAndHiddenAndDeletedPostsKeepTheirVisibility() {
        when(profile.find(author)).thenReturn(Optional.empty());
        service.consume(event(
                "social-content.post.moderated.v1",
                Map.of("postId", post, "authorUserId", author, "status", "HIDDEN", "likeCount", -1)));
        service.consume(event(
                "social-content.post.deleted.v1", Map.of("postId", post, "authorUserId", author, "status", "DELETED")));
        var items = ArgumentCaptor.forClass(FeedProjection.class);
        verify(projections, times(2)).upsertItem(items.capture());
        verify(projections, never()).updateAuthorSnapshot(any(), any(), any(), any());
        assertThat(items.getAllValues())
                .extracting(FeedProjection::visibility)
                .containsExactly(FeedVisibility.HIDDEN, FeedVisibility.REMOVED);
        assertThat(items.getAllValues().getFirst().payload())
                .containsEntry("engagement", Map.of("likes", 0L, "comments", 0L));
    }

    @Test
    void legacyProfileEventsWithFieldsStillProjectWhenLookupIsNotConfigured() {
        var legacy = new FeedService(queries, projections, Optional.empty());
        legacy.consume(event("profile.changed", Map.of("userId", author)));
        verifyNoInteractions(projections);
        legacy.consume(event("profile.changed", Map.of("userId", author, "displayName", "Previous producer")));
        verify(projections).updateAuthorSnapshot(author, "Previous producer", null, EVENT_TIME);
    }

    @Test
    void followAndUnfollowProjectTheSameDirectedPair() {
        UUID learner = UUID.randomUUID();
        Map<String, Object> pair = Map.of("followerUserId", learner, "followedUserId", author, "sourceVersion", 2);
        service.consume(event("social-graph.follow.created.v1", pair));
        service.consume(event("social-graph.follow.deleted.v1", pair));
        var order = inOrder(projections);
        order.verify(projections).upsertFollowing(learner, author, EVENT_TIME, 2L);
        order.verify(projections).deleteFollowing(learner, author);
    }

    @Test
    void feedCursorContinuesAfterLastReturnedItemAndCannotBeReusedByAnotherViewer() {
        UUID viewer = UUID.randomUUID();
        var type = FeedItemType.SOCIAL_POST;
        var first = new FeedItemView(UUID.randomUUID(), type, post, author, true, EVENT_TIME, Map.of());
        var second = new FeedItemView(UUID.randomUUID(), type, UUID.randomUUID(), author, false, EVENT_TIME, Map.of());
        when(queries.findVisibleItems(viewer, type, null, 2)).thenReturn(List.of(first, second));
        var firstPage = service.getFeed(viewer, new FeedQuery(type, 1, null));
        assertThat(firstPage.items()).containsExactly(first);
        assertThat(firstPage.hasMore()).isTrue();

        var cursor = new FeedCursor(0, EVENT_TIME, first.itemId());
        when(queries.findVisibleItems(viewer, type, cursor, 2)).thenReturn(List.of(second));
        var secondPage = service.getFeed(viewer, new FeedQuery(type, 1, firstPage.nextCursor()));
        assertThat(secondPage.items()).containsExactly(second);
        assertThat(secondPage.nextCursor()).isNull();
        assertThatThrownBy(() -> service.getFeed(UUID.randomUUID(), new FeedQuery(type, 1, firstPage.nextCursor())))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void marketplaceOpportunityCarriesFeeAndLocationAndAcceptedOfferHidesIt() {
        UUID opportunity = UUID.randomUUID();
        service.consume(event(
                "marketplace.opportunity.created",
                Map.of(
                        "opportunityId",
                        opportunity,
                        "learnerUserId",
                        author,
                        "feeAmount",
                        100000,
                        "feeUnit",
                        "HOUR",
                        "district",
                        "District",
                        "province",
                        "Province")));
        var item = ArgumentCaptor.forClass(FeedProjection.class);
        verify(projections).upsertItem(item.capture());
        assertThat(item.getValue().payload())
                .containsEntry("feeSummary", "100000 VND / hour")
                .containsEntry("locationSummary", "District, Province");
        service.consume(event("marketplace.offer.accepted", Map.of("opportunityId", opportunity)));
        verify(projections)
                .updateItemVisibility(
                        FeedItemType.TUTORING_OPPORTUNITY, opportunity, "CLOSED", FeedVisibility.HIDDEN, EVENT_TIME);
    }

    @Test
    void taxonomyEventsUseOpportunityFeedItemType() {
        UUID subject = UUID.randomUUID();
        service.consume(event("skill.subject.updated", Map.of("subjectId", subject, "name", "Mathematics")));
        verify(projections)
                .updateTaxonomyLabel(FeedItemType.TUTORING_OPPORTUNITY, subject, "subjectName", "Mathematics");
    }

    private FeedEvent event(String type, Map<String, Object> payload) {
        return new FeedEvent(UUID.randomUUID(), type, 1, EVENT_TIME, payload);
    }
}
