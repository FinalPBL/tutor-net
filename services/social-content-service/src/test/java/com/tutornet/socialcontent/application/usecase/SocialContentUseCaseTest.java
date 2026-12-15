package com.tutornet.socialcontent.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.tutornet.socialcontent.application.port.out.ActorContextPort;
import com.tutornet.socialcontent.application.port.out.IdGenerationPort;
import com.tutornet.socialcontent.application.port.out.ImageUploadPort;
import com.tutornet.socialcontent.application.port.out.PostEventPort;
import com.tutornet.socialcontent.application.port.out.SocialContentStore;
import com.tutornet.socialcontent.domain.SocialContent.Post;
import com.tutornet.socialcontent.domain.SocialContent.Status;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SocialContentUseCaseTest {
    private static final UUID ACTOR_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID POST_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private SocialContentStore store;
    private PostEventPort events;
    private ImageUploadPort uploads;
    private ActorContextPort actors;
    private SocialContentUseCase useCase;

    @BeforeEach
    void setUp() {
        store = mock(SocialContentStore.class);
        events = mock(PostEventPort.class);
        uploads = mock(ImageUploadPort.class);
        actors = mock(ActorContextPort.class);
        IdGenerationPort ids = () -> POST_ID;
        useCase = new SocialContentUseCase(store, events, uploads, actors, Clock.fixed(NOW, ZoneOffset.UTC), ids);
        when(actors.current())
                .thenReturn(new ActorContextPort.Actor(ACTOR_ID.toString(), Set.of("ROLE_LEARNER"), true));
    }

    @Test
    void learnerCanCreatePostAndEmitsEvent() {
        when(store.savePost(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Post post = useCase.createPost("  Study topic  ", null);

        assertThat(post.id()).isEqualTo(POST_ID);
        assertThat(post.content()).isEqualTo("Study topic");
        assertThat(post.status()).isEqualTo(Status.ACTIVE);
        verify(events).postCreated(post);
    }

    @Test
    void onlyPostOwnerCanUpdateContent() {
        when(store.findPost(POST_ID, ACTOR_ID, true))
                .thenReturn(Optional.of(post(UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc"), Status.ACTIVE)));

        assertThatThrownBy(() -> useCase.updatePost(POST_ID, "Changed", null))
                .isInstanceOf(SocialContentFailure.class)
                .hasMessageContaining("Only the owner");
    }

    @Test
    void hiddenPostIsNotReadableAndCannotReceiveLike() {
        when(store.findPost(POST_ID, ACTOR_ID, false)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.toggleLike(POST_ID))
                .isInstanceOf(SocialContentFailure.class)
                .hasMessageContaining("Post not found");
    }

    @Test
    void personalHideUsesViewerSubjectForReadsAndWrites() {
        UUID authorId = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
        when(store.findPost(POST_ID, ACTOR_ID, true)).thenReturn(Optional.of(post(authorId, Status.ACTIVE)));
        when(store.findHiddenPostIds(ACTOR_ID)).thenReturn(List.of(POST_ID));

        useCase.hidePostForViewer(POST_ID);
        assertThat(useCase.hiddenPostIds()).containsExactly(POST_ID);
        useCase.unhidePostForViewer(POST_ID);

        verify(store).addHiddenPost(ACTOR_ID, POST_ID);
        verify(store).removeHiddenPost(ACTOR_ID, POST_ID);
        verifyNoInteractions(events);
    }

    @Test
    void personalHideCannotBeSetForModeratedPost() {
        when(store.findPost(POST_ID, ACTOR_ID, true)).thenReturn(Optional.of(post(ACTOR_ID, Status.HIDDEN)));

        assertThatThrownBy(() -> useCase.hidePostForViewer(POST_ID))
                .isInstanceOfSatisfying(SocialContentFailure.class, failure -> assertThat(failure.status())
                        .isEqualTo(404));
    }

    @Test
    void nonAuthorRoleCannotReadOrChangePersonalHide() {
        when(actors.current()).thenReturn(new ActorContextPort.Actor(ACTOR_ID.toString(), Set.of("ROLE_ADMIN"), true));

        assertThatThrownBy(useCase::hiddenPostIds)
                .isInstanceOfSatisfying(SocialContentFailure.class, failure -> assertThat(failure.status())
                        .isEqualTo(403));
        assertThatThrownBy(() -> useCase.hidePostForViewer(POST_ID))
                .isInstanceOfSatisfying(SocialContentFailure.class, failure -> assertThat(failure.status())
                        .isEqualTo(403));
        assertThatThrownBy(() -> useCase.unhidePostForViewer(POST_ID))
                .isInstanceOfSatisfying(SocialContentFailure.class, failure -> assertThat(failure.status())
                        .isEqualTo(403));
        verifyNoInteractions(store, events);
    }

    @Test
    void learnerCannotModeratePost() {
        assertThatThrownBy(() -> useCase.moderatePost(POST_ID, true))
                .isInstanceOf(SocialContentFailure.class)
                .hasMessageContaining("Role is not allowed");
    }

    @Test
    void postCannotUseAnImageKeyOwnedByAnotherActor() {
        when(store.findPost(POST_ID, ACTOR_ID, true)).thenReturn(Optional.of(post(ACTOR_ID, Status.ACTIVE)));

        assertThatThrownBy(() -> useCase.updatePost(
                        POST_ID, "Updated", "social-content/cccccccc-cccc-cccc-cccc-cccccccccccc/object/image"))
                .isInstanceOf(SocialContentFailure.class)
                .hasMessageContaining("Invalid image object key");
    }

    private Post post(UUID owner, Status status) {
        return new Post(POST_ID, owner, "original", null, status, NOW, NOW, 0, 0, false);
    }
}
