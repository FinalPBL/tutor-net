package com.tutornet.notification.adapter.in.web;

import com.tutornet.notification.application.port.in.NotificationServicePort;
import com.tutornet.notification.domain.Notification;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's own inbox only; other users' notifications answer 404. */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    public record NotificationResponse(
            UUID id,
            Notification.Type type,
            String title,
            String body,
            Map<String, String> data,
            Instant readAt,
            Instant createdAt) {

        static NotificationResponse from(Notification n) {
            return new NotificationResponse(n.id(), n.type(), n.title(), n.body(), n.data(), n.readAt(), n.createdAt());
        }
    }

    public record UnreadCountResponse(long count) {}

    private final NotificationServicePort service;
    private final CurrentUser currentUser;

    public NotificationController(NotificationServicePort service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping
    public List<NotificationResponse> listMine(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listMine(currentUser.id(), page, size).stream()
                .map(NotificationResponse::from)
                .toList();
    }

    @GetMapping("/unread-count")
    public UnreadCountResponse unreadCount() {
        return new UnreadCountResponse(service.unreadCount(currentUser.id()));
    }

    @PatchMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@PathVariable UUID id) {
        service.markRead(currentUser.id(), id);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead() {
        service.markAllRead(currentUser.id());
    }
}
