package com.tutornet.socialcontent.application.usecase;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.tutornet.socialcontent.application.port.out.ContentIdGenerator;
import com.tutornet.socialcontent.application.port.out.PostEventPublisher;
import com.tutornet.socialcontent.application.port.out.SocialContentRepository;
import com.tutornet.socialcontent.application.port.out.SocialContentRepository.Post;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SocialContentUseCaseTest {
    private final SocialContentRepository repository = mock(SocialContentRepository.class);
    private final PostEventPublisher events = mock(PostEventPublisher.class);
    private final ContentIdGenerator ids = mock(ContentIdGenerator.class);
    private final UUID user = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private final UUID postId = UUID.fromString("20000000-0000-0000-0000-000000000002");
    private final Instant now = Instant.parse("2026-11-01T00:00:00Z");
    private SocialContentUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new SocialContentUseCase(repository, events, Clock.fixed(now, ZoneOffset.UTC), ids);
        when(ids.nextId()).thenReturn(postId);
    }

    @Test
    void createsActivePostAndEmitsEvent() {
        Post post = new Post(postId, user, "Study notes", "posts/" + user + "/abc", "ACTIVE", now, now, 0, 0);
        when(repository.savePost(any())).thenReturn(post);
        assertEquals(post, useCase.createPost(user, " Study notes ", post.imageObjectKey()));
        verify(events).created(post);
    }

    @Test
    void rejectsImageObjectKeyOwnedByAnotherUser() {
        assertThrows(
                SocialContentException.class, () -> useCase.createPost(user, "Text", "posts/other-user/image.png"));
        verify(repository, never()).savePost(any());
    }

    @Test
    void onlyOwnerCanUpdatePost() {
        UUID other = UUID.randomUUID();
        when(repository.findPost(postId, true))
                .thenReturn(Optional.of(new Post(postId, user, "old", null, "ACTIVE", now, now, 0, 0)));
        assertThrows(SocialContentException.class, () -> useCase.updatePost(other, postId, "new", null));
        verify(repository, never()).savePost(any());
    }

    @Test
    void hiddenPostCannotBeLiked() {
        when(repository.findPost(postId, false)).thenReturn(Optional.empty());
        assertThrows(SocialContentException.class, () -> useCase.toggleLike(user, postId));
        verify(repository, never()).toggleLike(any(), any(), any());
    }

    @Test
    void togglesLikeStateReturnedByPersistence() {
        when(repository.findPost(postId, false))
                .thenReturn(Optional.of(new Post(postId, user, "text", null, "ACTIVE", now, now, 0, 0)));
        when(repository.toggleLike(postId, user, now)).thenReturn(true, false);
        assertTrue(useCase.toggleLike(user, postId));
        assertFalse(useCase.toggleLike(user, postId));
    }

    @Test
    void emitsDeleteEventWithinUseCaseMutation() {
        when(repository.findPost(postId, true))
                .thenReturn(Optional.of(new Post(postId, user, "old", null, "ACTIVE", now, now, 0, 0)));
        useCase.deletePost(user, postId, false);
        verify(repository).deletePost(postId);
        verify(events).deleted(postId, user, now);
    }
}
