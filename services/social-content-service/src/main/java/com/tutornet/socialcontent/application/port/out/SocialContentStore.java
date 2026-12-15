package com.tutornet.socialcontent.application.port.out;

import com.tutornet.socialcontent.domain.SocialContent.Comment;
import com.tutornet.socialcontent.domain.SocialContent.Post;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SocialContentStore {
    record Page<T>(List<T> items, int page, int size, long totalElements) {}

    Optional<Post> findPost(UUID postId, UUID actorId, boolean includeHidden);

    void lockPost(UUID postId);

    void lockComment(UUID commentId);

    void recordModeration(UUID actorId, String targetType, UUID targetId, String action, Instant occurredAt);

    Page<Post> findPosts(UUID actorId, int page, int size, boolean includeHidden);

    Post savePost(Post post);

    boolean deletePost(UUID postId);

    List<UUID> findHiddenPostIds(UUID viewerId);

    void addHiddenPost(UUID viewerId, UUID postId);

    void removeHiddenPost(UUID viewerId, UUID postId);

    Optional<Comment> findComment(UUID commentId);

    Page<Comment> findComments(UUID postId, int page, int size, boolean includeHidden);

    Comment saveComment(Comment comment);

    void requireActivePost(UUID postId);

    boolean deleteComment(UUID commentId);

    boolean toggleLike(UUID postId, UUID userId, Instant createdAt);

    void setLike(UUID postId, UUID userId, boolean liked, Instant createdAt);

    long countLikes(UUID postId);

    void deleteLikesByUser(UUID userId);
}
