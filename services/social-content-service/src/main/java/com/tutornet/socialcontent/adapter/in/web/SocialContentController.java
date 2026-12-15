package com.tutornet.socialcontent.adapter.in.web;

import com.tutornet.socialcontent.application.port.out.ImageUploadPort.UploadUrl;
import com.tutornet.socialcontent.application.port.out.SocialContentStore.Page;
import com.tutornet.socialcontent.application.usecase.SocialContentUseCase;
import com.tutornet.socialcontent.application.usecase.SocialContentUseCase.LikeResult;
import com.tutornet.socialcontent.domain.SocialContent.Comment;
import com.tutornet.socialcontent.domain.SocialContent.Post;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class SocialContentController {
    private final SocialContentUseCase useCase;

    public SocialContentController(SocialContentUseCase useCase) {
        this.useCase = useCase;
    }

    @GetMapping("/moderation/posts")
    public Page<Post> moderationPosts(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return useCase.moderationPosts(page, size);
    }

    @GetMapping("/moderation/posts/{postId}/comments")
    public Page<Comment> moderationComments(
            @PathVariable UUID postId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return useCase.moderationComments(postId, page, size);
    }

    @GetMapping("/posts")
    public Page<Post> listPosts(
            @RequestParam(defaultValue = "0") @PositiveOrZero int page,
            @RequestParam(defaultValue = "20") @Positive int size) {
        return useCase.listPosts(page, size);
    }

    @GetMapping("/posts/{postId}")
    public Post getPost(@PathVariable UUID postId) {
        return useCase.getPost(postId);
    }

    @GetMapping("/posts/hidden")
    public HiddenPostPreferences hiddenPostPreferences() {
        return new HiddenPostPreferences(useCase.hiddenPostIds());
    }

    @PutMapping("/posts/{postId}/hidden")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hidePostForViewer(@PathVariable UUID postId) {
        useCase.hidePostForViewer(postId);
    }

    @DeleteMapping("/posts/{postId}/hidden")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unhidePostForViewer(@PathVariable UUID postId) {
        useCase.unhidePostForViewer(postId);
    }

    @GetMapping("/posts/{postId}/image-url")
    public SocialContentUseCase.ImageReadUrl imageReadUrl(@PathVariable UUID postId) {
        return useCase.imageReadUrl(postId);
    }

    @PostMapping("/posts")
    @ResponseStatus(HttpStatus.CREATED)
    public Post createPost(@Valid @RequestBody PostRequest request) {
        return useCase.createPost(request.content(), request.imageObjectKey());
    }

    @PutMapping("/posts/{postId}")
    public Post updatePost(@PathVariable UUID postId, @Valid @RequestBody PostRequest request) {
        return useCase.updatePost(postId, request.content(), request.imageObjectKey());
    }

    @DeleteMapping("/posts/{postId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePost(@PathVariable UUID postId) {
        useCase.deletePost(postId);
    }

    @PostMapping("/posts/{postId}/moderation/hide")
    public Post hidePost(@PathVariable UUID postId) {
        return useCase.moderatePost(postId, true);
    }

    @PostMapping("/posts/{postId}/moderation/restore")
    public Post restorePost(@PathVariable UUID postId) {
        return useCase.moderatePost(postId, false);
    }

    @GetMapping("/posts/{postId}/comments")
    public Page<Comment> listComments(
            @PathVariable UUID postId,
            @RequestParam(defaultValue = "0") @PositiveOrZero int page,
            @RequestParam(defaultValue = "20") @Positive int size) {
        return useCase.listComments(postId, page, size);
    }

    @PostMapping("/posts/{postId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public Comment createComment(@PathVariable UUID postId, @Valid @RequestBody ContentRequest request) {
        return useCase.createComment(postId, request.content());
    }

    @PutMapping("/comments/{commentId}")
    public Comment updateComment(@PathVariable UUID commentId, @Valid @RequestBody ContentRequest request) {
        return useCase.updateComment(commentId, request.content());
    }

    @DeleteMapping("/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@PathVariable UUID commentId) {
        useCase.deleteComment(commentId);
    }

    @PostMapping("/comments/{commentId}/moderation/hide")
    public Comment hideComment(@PathVariable UUID commentId) {
        return useCase.moderateComment(commentId, true);
    }

    @PostMapping("/comments/{commentId}/moderation/restore")
    public Comment restoreComment(@PathVariable UUID commentId) {
        return useCase.moderateComment(commentId, false);
    }

    @PostMapping("/posts/{postId}/like")
    public LikeResult toggleLike(@PathVariable UUID postId) {
        return useCase.toggleLike(postId);
    }

    @PutMapping("/posts/{postId}/like")
    public LikeResult like(@PathVariable UUID postId) {
        return useCase.setLike(postId, true);
    }

    @DeleteMapping("/posts/{postId}/like")
    public LikeResult unlike(@PathVariable UUID postId) {
        return useCase.setLike(postId, false);
    }

    @PostMapping("/images/upload-url")
    public UploadUrl createImageUploadUrl(@Valid @RequestBody ImageUploadRequest request) {
        return useCase.createImageUpload(request.contentType(), request.contentLength());
    }

    public record PostRequest(@NotBlank String content, String imageObjectKey) {}

    public record ContentRequest(@NotBlank String content) {}

    public record HiddenPostPreferences(List<UUID> postIds) {}

    public record ImageUploadRequest(@NotBlank String contentType, long contentLength) {}
}
