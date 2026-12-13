package com.tutornet.notification.adapter.in.web;

import com.tutornet.notification.application.usecase.DevicePresenceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Reports only the authenticated user's view state for one of their registered push devices. */
@RestController
@ConditionalOnProperty(prefix = "notification.presence", name = "enabled", havingValue = "true")
@RequestMapping("/api/v1/notifications/devices/{deviceId}/presence/{sessionId}")
public class DevicePresenceController {
    public record PresenceRequest(@NotNull UUID activeConversationId) {}

    private final DevicePresenceService presence;
    private final CurrentUser currentUser;

    public DevicePresenceController(DevicePresenceService presence, CurrentUser currentUser) {
        this.presence = presence;
        this.currentUser = currentUser;
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(
            @PathVariable UUID deviceId, @PathVariable UUID sessionId, @Valid @RequestBody PresenceRequest request) {
        try {
            presence.update(currentUser.id(), deviceId, sessionId, request.activeConversationId());
        } catch (DevicePresenceService.DeviceNotOwnedException missing) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Device not found");
        }
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@PathVariable UUID deviceId, @PathVariable UUID sessionId) {
        try {
            presence.clear(currentUser.id(), deviceId, sessionId);
        } catch (DevicePresenceService.DeviceNotOwnedException missing) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Device not found");
        }
    }
}
