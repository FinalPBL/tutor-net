package com.tutornet.notification.adapter.in.web;

import com.tutornet.notification.application.port.out.PushTokenStore;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;
import java.time.Clock;

@RestController
@RequestMapping("/api/v1/notifications/devices")
public class PushDeviceController {
    public record RegisterDevice(@NotBlank String token,
            @NotBlank @Pattern(regexp = "ANDROID|IOS|WEB") String platform) {}
    public record DeviceResponse(UUID id) {}

    private final PushTokenStore devices;
    private final CurrentUser currentUser;
    private final Clock clock;

    public PushDeviceController(PushTokenStore devices, CurrentUser currentUser, Clock clock) {
        this.devices = devices;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DeviceResponse register(@Valid @RequestBody RegisterDevice request) {
        return new DeviceResponse(devices.register(currentUser.id(), request.token(), request.platform(), clock.instant()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable UUID id) {
        if (!devices.remove(currentUser.id(), id)) throw new org.springframework.web.server.ResponseStatusException(
                HttpStatus.NOT_FOUND, "Device not found");
    }
}
