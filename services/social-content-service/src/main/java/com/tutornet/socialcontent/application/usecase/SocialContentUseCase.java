package com.tutornet.socialcontent.application.usecase;

import com.tutornet.socialcontent.application.port.out.ActorContextPort;
import com.tutornet.socialcontent.application.port.out.ActorContextPort.Actor;
import com.tutornet.socialcontent.application.port.out.IdGenerationPort;
import com.tutornet.socialcontent.application.port.out.ImageUploadPort;
import com.tutornet.socialcontent.application.port.out.PostEventPort;
import com.tutornet.socialcontent.application.port.out.SocialContentStore;
import com.tutornet.socialcontent.application.port.out.SocialContentStore.Page;
import com.tutornet.socialcontent.domain.SocialContent.Comment;
import com.tutornet.socialcontent.domain.SocialContent.Post;
import com.tutornet.socialcontent.domain.SocialContent.Status;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SocialContentUseCase {
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> AUTHOR_ROLES = Set.of("ROLE_LEARNER", "ROLE_TUTOR");

    private final SocialContentStore store;
    private final PostEventPort events;
    private final ImageUploadPort uploads;
    private final ActorContextPort actors;
    private final Clock clock;
    private final IdGenerationPort ids;

    public SocialContentUseCase(
            SocialContentStore store,
            PostEventPort events,
            ImageUploadPort uploads,
            ActorContextPort actors,
            Clock clock,
            IdGenerationPort ids) {
        this.store = store;
        this.events = events;
        this.uploads = uploads;
        this.actors = actors;
        this.clock = clock;
        this.ids = ids;
    }

    @Transactional(readOnly = true)
    public Page<Post> listPosts(int page, int size) {
        UUID actor = optionalActorId();
        return store.findPosts(actor, page, checkedSize(size), false);
    }

    @Transactional(readOnly = true)
    public Post getPost(UUID id) {
        return findPost(id, false);
    }

    @Transactional
    public Post createPost(String content, String imageObjectKey) {
        Actor actor = requireRole(AUTHOR_ROLES);
        UUID actorId = actorId(actor);
        String body = requireContent(content);
        String image = validateObjectKey(imageObjectKey, actorId);
        var now = clock.instant();
        Post post = new Post(ids.nextId(), actorId, body, image, Status.ACTIVE, now, now, 0, 0, false);
        Post saved = store.savePost(post);
        events.postCreated(saved);
        return saved;
    }

    @Transactional
    public Post updatePost(UUID id, String content, String imageObjectKey) {
        UUID actor = actorId(requireRole(AUTHOR_ROLES));
        Post current = findPost(id, true);
        requireOwner(current.authorUserId(), actor);
        if (current.status() != Status.ACTIVE) throw conflict("A hidden post cannot be updated");
        Post updated = new Post(
                current.id(),
                current.authorUserId(),
                requireContent(content),
                validateObjectKey(imageObjectKey, actor),
                current.status(),
                current.createdAt(),
                clock.instant(),
                current.likeCount(),
                current.commentCount(),
                current.likedByActor());
        Post saved = store.savePost(updated);
        events.postUpdated(saved);
        return saved;
    }

    @Transactional
    public void deletePost(UUID id) {
        UUID actor = actorId(requireRole(AUTHOR_ROLES));
        Post current = findPost(id, true);
        requireOwner(current.authorUserId(), actor);
        if (!store.deletePost(id)) throw notFound("Post not found");
        events.postDeleted(current);
    }

    @Transactional
    public Post moderatePost(UUID id, boolean hidden) {
        UUID admin = actorId(requireRole(Set.of("ROLE_ADMIN")));
        Post current = findPost(id, true);
        Status status = hidden ? Status.HIDDEN : Status.ACTIVE;
        if (current.status() == status) return current;
        Post updated = new Post(
                current.id(),
                current.authorUserId(),
                current.content(),
                current.imageObjectKey(),
                status,
                current.createdAt(),
                clock.instant(),
                current.likeCount(),
                current.commentCount(),
                current.likedByActor());
        Post saved = store.savePost(updated);
        events.postModerated(saved);
        store.recordModeration(admin, "POST", id, hidden ? "HIDE" : "RESTORE", clock.instant());
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<Comment> listComments(UUID postId, int page, int size) {
        findPost(postId, false);
        return store.findComments(postId, optionalActorId(), checkedPage(page), checkedSize(size), false);
    }

    @Transactional
    public Comment createComment(UUID postId, String content) {
        UUID actor = actorId(requireRole(AUTHOR_ROLES));
        findPost(postId, false);
        store.requireActivePost(postId);
        var now = clock.instant();
        Comment saved = store.saveComment(
                new Comment(ids.nextId(), postId, actor, requireContent(content), Status.ACTIVE, now, now));
        events.postEngagementUpdated(findPost(postId, false));
        return saved;
    }

    @Transactional
    public Comment updateComment(UUID id, String content) {
        UUID actor = actorId(requireRole(AUTHOR_ROLES));
        Comment current = findComment(id);
        store.requireActivePost(current.postId());
        requireOwner(current.authorUserId(), actor);
        if (current.status() != Status.ACTIVE) throw conflict("A hidden comment cannot be updated");
        return store.saveComment(new Comment(
                current.id(),
                current.postId(),
                current.authorUserId(),
                requireContent(content),
                current.status(),
                current.createdAt(),
                clock.instant(),
                current.likeCount(),
                current.likedByActor()));
    }

    @Transactional
    public void deleteComment(UUID id) {
        UUID actor = actorId(requireRole(AUTHOR_ROLES));
        Comment current = findComment(id);
        requireOwner(current.authorUserId(), actor);
        if (!store.deleteComment(id)) throw notFound("Comment not found");
        events.postEngagementUpdated(findPost(current.postId(), true));
    }

    @Transactional
    public LikeResult setCommentLike(UUID id, boolean liked) {
        UUID actor = actorId(requireRole(AUTHOR_ROLES));
        Comment comment = findComment(id);
        findPost(comment.postId(), false);
        if (comment.status() != Status.ACTIVE) throw notFound("Comment not found");
        store.setCommentLike(id, actor, liked, clock.instant());
        Comment updated = store.findComment(id, actor).orElseThrow(() -> notFound("Comment not found"));
        return new LikeResult(updated.likedByActor(), updated.likeCount());
    }

    @Transactional
    public Comment moderateComment(UUID id, boolean hidden) {
        UUID admin = actorId(requireRole(Set.of("ROLE_ADMIN")));
        Comment current = findComment(id);
        Status status = hidden ? Status.HIDDEN : Status.ACTIVE;
        if (current.status() == status) return current;
        Comment saved = store.saveComment(new Comment(
                current.id(),
                current.postId(),
                current.authorUserId(),
                current.content(),
                status,
                current.createdAt(),
                clock.instant(),
                current.likeCount(),
                current.likedByActor()));
        events.postEngagementUpdated(findPost(current.postId(), true));
        store.recordModeration(admin, "COMMENT", id, hidden ? "HIDE" : "RESTORE", clock.instant());
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<Post> moderationPosts(int page, int size) {
        UUID admin = actorId(requireRole(Set.of("ROLE_ADMIN")));
        return store.findPosts(admin, checkedPage(page), checkedSize(size), true);
    }

    @Transactional(readOnly = true)
    public Page<Comment> moderationComments(UUID postId, int page, int size) {
        UUID admin = actorId(requireRole(Set.of("ROLE_ADMIN")));
        store.findPost(postId, admin, true).orElseThrow(() -> notFound("Post not found"));
        return store.findComments(postId, admin, checkedPage(page), checkedSize(size), true);
    }

    private int checkedPage(int page) {
        if (page < 0) throw failure(400, "page must be nonnegative");
        return page;
    }

    @Transactional
    public LikeResult toggleLike(UUID postId) {
        UUID actor = actorId(requireRole(AUTHOR_ROLES));
        findPost(postId, false);
        boolean liked = store.toggleLike(postId, actor, clock.instant());
        events.postEngagementUpdated(findPost(postId, false));
        return new LikeResult(liked, store.countLikes(postId));
    }

    @Transactional(readOnly = true)
    public ImageUploadPort.UploadUrl createImageUpload(String contentType, long contentLength) {
        UUID actor = actorId(requireRole(AUTHOR_ROLES));
        return uploads.createUploadUrl(actor, contentType, contentLength);
    }

    @Transactional
    public LikeResult setLike(UUID postId, boolean liked) {
        UUID actor = actorId(requireRole(AUTHOR_ROLES));
        findPost(postId, false);
        store.setLike(postId, actor, liked, clock.instant());
        events.postEngagementUpdated(findPost(postId, false));
        return new LikeResult(liked, store.countLikes(postId));
    }

    @Transactional(readOnly = true)
    public ImageReadUrl imageReadUrl(UUID postId) {
        Post post = findPost(postId, false);
        if (post.imageObjectKey() == null) throw notFound("Post has no image");
        return new ImageReadUrl(uploads.createReadUrl(post.imageObjectKey()));
    }

    public record ImageReadUrl(String url) {}

    private Post findPost(UUID id, boolean includeHidden) {
        if (includeHidden) store.lockPost(id);
        return store.findPost(id, optionalActorId(), includeHidden).orElseThrow(() -> notFound("Post not found"));
    }

    private Comment findComment(UUID id) {
        Comment comment = store.findComment(id, optionalActorId()).orElseThrow(() -> notFound("Comment not found"));
        findPost(comment.postId(), true);
        store.lockComment(id);
        return store.findComment(id, optionalActorId()).orElseThrow(() -> notFound("Comment not found"));
    }

    private Actor requireRole(Set<String> allowed) {
        Actor actor = actors.current();
        if (!actor.authenticated()) throw failure(401, "Authentication is required");
        if (actor.authorities().stream().noneMatch(allowed::contains))
            throw failure(403, "Role is not allowed for this operation");
        return actor;
    }

    private UUID optionalActorId() {
        Actor actor = actors.current();
        if (!actor.authenticated()) return null;
        return actorId(actor);
    }

    private UUID actorId(Actor actor) {
        try {
            return UUID.fromString(actor.id());
        } catch (RuntimeException ex) {
            throw failure(401, "JWT subject must be a UUID");
        }
    }

    private int checkedSize(int size) {
        if (size < 1 || size > MAX_PAGE_SIZE) throw failure(400, "size must be 1-100");
        return size;
    }

    private String requireContent(String content) {
        if (content == null || content.isBlank()) throw failure(400, "content is required");
        return content.trim();
    }

    private String validateObjectKey(String key, UUID ownerId) {
        if (key == null || key.isBlank()) return null;
        String ownerPrefix = "social-content/" + ownerId + "/";
        if (key.length() > 512 || key.startsWith("/") || key.contains("..") || !key.startsWith(ownerPrefix))
            throw failure(400, "Invalid image object key");
        uploads.requireStoredImage(key);
        return key;
    }

    private void requireOwner(UUID ownerId, UUID actorId) {
        if (!ownerId.equals(actorId)) throw failure(403, "Only the owner may manage this content");
    }

    private SocialContentFailure notFound(String message) {
        return failure(404, message);
    }

    private SocialContentFailure conflict(String message) {
        return failure(409, message);
    }

    private SocialContentFailure failure(int status, String message) {
        return new SocialContentFailure(status, message);
    }

    public record LikeResult(boolean liked, long likeCount) {}
}
