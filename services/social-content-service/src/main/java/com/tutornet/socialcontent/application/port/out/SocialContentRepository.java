package com.tutornet.socialcontent.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SocialContentRepository {
    record Post(
            UUID id,
            UUID authorId,
            String content,
            String imageObjectKey,
            String status,
            Instant createdAt,
            Instant updatedAt,
            long likeCount,
            long commentCount) {}

    record Comment(
            UUID id, UUID postId, UUID authorId, String content, String status, Instant createdAt, Instant updatedAt) {}

    Optional<Post> findPost(UUID id, boolean includeHidden);

    List<Post> listPosts(int limit, int offset);

    Post savePost(Post post);

    void deletePost(UUID id);

    Optional<Comment> findComment(UUID id, boolean includeHidden);

    List<Comment> listComments(UUID postId, int limit, int offset);

    Comment saveComment(Comment comment);

    void deleteComment(UUID id);

    Boolean toggleLike(UUID postId, UUID userId, Instant now);
}
