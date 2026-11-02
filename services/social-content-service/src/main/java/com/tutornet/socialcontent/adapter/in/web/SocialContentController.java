package com.tutornet.socialcontent.adapter.in.web;

import com.tutornet.socialcontent.application.port.out.ContentIdGenerator;
import com.tutornet.socialcontent.application.port.out.ObjectUploadPort;
import com.tutornet.socialcontent.application.usecase.SocialContentException;
import com.tutornet.socialcontent.application.usecase.SocialContentUseCase;
import com.tutornet.socialcontent.platform.security.CurrentActor;
import com.tutornet.socialcontent.platform.security.CurrentActorProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class SocialContentController {
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");
    private final SocialContentUseCase content;
    private final CurrentActorProvider actors;
    private final ObjectUploadPort uploads;
    private final ContentIdGenerator ids;

    public SocialContentController(
            SocialContentUseCase content,
            CurrentActorProvider actors,
            ObjectUploadPort uploads,
            ContentIdGenerator ids) {
        this.content = content;
        this.actors = actors;
        this.uploads = uploads;
        this.ids = ids;
    }

    @PostMapping("/posts")
    @ResponseStatus(HttpStatus.CREATED)
    public Object createPost(@Valid @RequestBody PostRequest request) {
        UUID actor = actor(Set.of("LEARNER", "TUTOR"));
        return content.createPost(actor, request.content(), request.imageObjectKey());
    }

    @GetMapping("/posts")
    public Object listPosts(
            @RequestParam(defaultValue = "20") int limit, @RequestParam(defaultValue = "0") int offset) {
        return content.listPosts(limit, offset);
    }

    @GetMapping("/posts/{postId}")
    public Object getPost(@PathVariable UUID postId) {
        return content.getPost(postId, isAdmin());
    }

    @PatchMapping("/posts/{postId}")
    public Object updatePost(@PathVariable UUID postId, @Valid @RequestBody PostRequest request) {
        return content.updatePost(
                actor(Set.of("LEARNER", "TUTOR")), postId, request.content(), request.imageObjectKey());
    }

    @DeleteMapping("/posts/{postId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePost(@PathVariable UUID postId) {
        CurrentActor actor = current();
        if (!hasRole(actor, "ADMIN")) actor(Set.of("LEARNER", "TUTOR"));
        content.deletePost(actorId(actor), postId, hasRole(actor, "ADMIN"));
    }

    @PostMapping("/posts/{postId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public Object createComment(@PathVariable UUID postId, @Valid @RequestBody CommentRequest request) {
        return content.createComment(actor(Set.of("LEARNER", "TUTOR")), postId, request.content());
    }

    @GetMapping("/posts/{postId}/comments")
    public Object listComments(
            @PathVariable UUID postId,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return content.listComments(postId, limit, offset);
    }

    @DeleteMapping("/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@PathVariable UUID commentId) {
        CurrentActor actor = current();
        if (!hasRole(actor, "ADMIN")) actor(Set.of("LEARNER", "TUTOR"));
        content.deleteComment(actorId(actor), commentId, hasRole(actor, "ADMIN"));
    }

    @PostMapping("/posts/{postId}/likes")
    public Object toggleLike(@PathVariable UUID postId) {
        return new LikeResponse(content.toggleLike(actor(Set.of("LEARNER", "TUTOR")), postId));
    }

    @PostMapping("/media/uploads")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadResponse presign(@Valid @RequestBody UploadRequest request) {
        UUID owner = actor(Set.of("LEARNER", "TUTOR"));
        String type = request.contentType().toLowerCase(Locale.ROOT);
        if (!IMAGE_TYPES.contains(type)) throw SocialContentException.badRequest("Unsupported image content type.");
        String key = "posts/" + owner + "/" + ids.nextId();
        return new UploadResponse(key, uploads.createUploadUrl(key, type), type);
    }

    @PatchMapping("/admin/posts/{postId}/moderation")
    public Object moderatePost(@PathVariable UUID postId, @Valid @RequestBody ModerationRequest request) {
        requireAdmin();
        return content.moderatePost(postId, request.active());
    }

    @PatchMapping("/admin/comments/{commentId}/moderation")
    public Object moderateComment(@PathVariable UUID commentId, @Valid @RequestBody ModerationRequest request) {
        requireAdmin();
        return content.moderateComment(commentId, request.active());
    }

    private UUID actor(Set<String> roles) {
        CurrentActor actor = current();
        if (roles.stream().noneMatch(role -> hasRole(actor, role))) throw SocialContentException.forbidden();
        return actorId(actor);
    }

    private void requireAdmin() {
        if (!hasRole(current(), "ADMIN")) throw SocialContentException.forbidden();
    }

    private boolean isAdmin() {
        CurrentActor actor = actors.current();
        return actor != null && hasRole(actor, "ADMIN");
    }

    private CurrentActor current() {
        CurrentActor actor = actors.current();
        if (actor == null || !actor.authenticated())
            throw new BadCredentialsException("Authenticated user identity is missing.");
        return actor;
    }

    private static UUID actorId(CurrentActor actor) {
        try {
            return UUID.fromString(actor.id());
        } catch (Exception ex) {
            throw new BadCredentialsException("Authenticated user identity is not a UUID.", ex);
        }
    }

    private static boolean hasRole(CurrentActor actor, String role) {
        return actor != null
                && actor.authorities() != null
                && (actor.authorities().contains("ROLE_" + role)
                        || actor.authorities().contains("SCOPE_" + role.toLowerCase(Locale.ROOT))
                        || actor.authorities().contains("ROLE_" + role.toLowerCase(Locale.ROOT)));
    }

    public record PostRequest(
            @NotBlank String content, @Size(max = 512) String imageObjectKey) {}

    public record CommentRequest(@NotBlank String content) {}

    public record UploadRequest(@NotBlank String contentType) {}

    public record UploadResponse(String objectKey, String uploadUrl, String contentType) {}

    public record ModerationRequest(boolean active) {}

    public record LikeResponse(boolean liked) {}
}
