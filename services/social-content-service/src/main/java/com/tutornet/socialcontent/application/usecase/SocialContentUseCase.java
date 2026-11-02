package com.tutornet.socialcontent.application.usecase;

import com.tutornet.socialcontent.application.port.out.ContentIdGenerator;
import com.tutornet.socialcontent.application.port.out.PostEventPublisher;
import com.tutornet.socialcontent.application.port.out.SocialContentRepository;
import com.tutornet.socialcontent.application.port.out.SocialContentRepository.Comment;
import com.tutornet.socialcontent.application.port.out.SocialContentRepository.Post;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SocialContentUseCase {
    private final SocialContentRepository repository;
    private final PostEventPublisher events;
    private final Clock clock;
    private final ContentIdGenerator ids;

    public SocialContentUseCase(
            SocialContentRepository repository, PostEventPublisher events, Clock clock, ContentIdGenerator ids) {
        this.repository = repository;
        this.events = events;
        this.clock = clock;
        this.ids = ids;
    }

    @Transactional
    public Post createPost(UUID actor, String content, String imageKey) {
        validateContent(content);
        validateImageKey(actor, imageKey);
        var now = clock.instant();
        Post post =
                repository.savePost(new Post(ids.nextId(), actor, content.trim(), imageKey, "ACTIVE", now, now, 0, 0));
        events.created(post);
        return post;
    }

    @Transactional
    public Post updatePost(UUID actor, UUID id, String content, String imageKey) {
        Post current = repository.findPost(id, true).orElseThrow(SocialContentException::notFound);
        requireOwner(actor, current.authorId());
        if (!"ACTIVE".equals(current.status())) throw SocialContentException.conflict("Hidden posts cannot be edited.");
        validateContent(content);
        validateImageKey(actor, imageKey);
        Post updated = repository.savePost(new Post(
                id,
                actor,
                content.trim(),
                imageKey,
                current.status(),
                current.createdAt(),
                clock.instant(),
                current.likeCount(),
                current.commentCount()));
        events.updated(updated);
        return updated;
    }

    @Transactional(readOnly = true)
    public Post getPost(UUID id, boolean admin) {
        return repository.findPost(id, admin).orElseThrow(SocialContentException::notFound);
    }

    @Transactional(readOnly = true)
    public List<Post> listPosts(int limit, int offset) {
        return repository.listPosts(pageSize(limit), Math.max(0, offset));
    }

    @Transactional
    public void deletePost(UUID actor, UUID id, boolean admin) {
        Post post = repository.findPost(id, true).orElseThrow(SocialContentException::notFound);
        if (!admin) requireOwner(actor, post.authorId());
        repository.deletePost(id);
        events.deleted(id, post.authorId(), clock.instant());
    }

    @Transactional
    public Post moderatePost(UUID id, boolean active) {
        Post post = repository.findPost(id, true).orElseThrow(SocialContentException::notFound);
        Post changed = repository.savePost(new Post(
                id,
                post.authorId(),
                post.content(),
                post.imageObjectKey(),
                active ? "ACTIVE" : "HIDDEN",
                post.createdAt(),
                clock.instant(),
                post.likeCount(),
                post.commentCount()));
        if (active) events.updated(changed);
        else events.hidden(id, post.authorId(), changed.updatedAt());
        return changed;
    }

    @Transactional
    public Comment createComment(UUID actor, UUID postId, String content) {
        validateContent(content);
        repository.findPost(postId, false).orElseThrow(SocialContentException::notFound);
        var now = clock.instant();
        return repository.saveComment(new Comment(ids.nextId(), postId, actor, content.trim(), "ACTIVE", now, now));
    }

    @Transactional(readOnly = true)
    public List<Comment> listComments(UUID postId, int limit, int offset) {
        repository.findPost(postId, false).orElseThrow(SocialContentException::notFound);
        return repository.listComments(postId, pageSize(limit), Math.max(0, offset));
    }

    @Transactional
    public void deleteComment(UUID actor, UUID id, boolean admin) {
        Comment comment = repository.findComment(id, true).orElseThrow(SocialContentException::notFound);
        if (!admin) requireOwner(actor, comment.authorId());
        repository.deleteComment(id);
    }

    @Transactional
    public Comment moderateComment(UUID id, boolean active) {
        Comment comment = repository.findComment(id, true).orElseThrow(SocialContentException::notFound);
        return repository.saveComment(new Comment(
                id,
                comment.postId(),
                comment.authorId(),
                comment.content(),
                active ? "ACTIVE" : "HIDDEN",
                comment.createdAt(),
                clock.instant()));
    }

    @Transactional
    public boolean toggleLike(UUID actor, UUID postId) {
        repository.findPost(postId, false).orElseThrow(SocialContentException::notFound);
        Boolean result = repository.toggleLike(postId, actor, clock.instant());
        if (result == null) throw SocialContentException.notFound();
        return result;
    }

    private static void requireOwner(UUID actor, UUID owner) {
        if (!owner.equals(actor)) throw SocialContentException.forbidden();
    }

    private static void validateContent(String content) {
        if (content == null || content.isBlank()) throw SocialContentException.badRequest("Content must not be blank.");
    }

    private static void validateImageKey(UUID actor, String imageKey) {
        if (imageKey != null && (imageKey.length() > 512 || !imageKey.startsWith("posts/" + actor + "/")))
            throw SocialContentException.badRequest("Image object key is invalid or not owned by this user.");
    }

    private static int pageSize(int size) {
        return Math.max(1, Math.min(size, 100));
    }
}
