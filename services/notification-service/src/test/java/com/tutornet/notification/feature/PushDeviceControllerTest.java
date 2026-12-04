package com.tutornet.notification.feature;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.tutornet.notification.adapter.in.web.CurrentUser;
import com.tutornet.notification.adapter.in.web.PushDeviceController;
import com.tutornet.notification.application.port.out.PushTokenStore;
import java.util.UUID;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class PushDeviceControllerTest {
    @Test
    void registrationAndRemovalAlwaysUseAuthenticatedUser() {
        PushTokenStore store = mock(PushTokenStore.class);
        CurrentUser user = mock(CurrentUser.class);
        UUID actor = UUID.randomUUID(), device = UUID.randomUUID();
        Instant now = Instant.parse("2026-01-02T03:04:05Z");
        when(user.id()).thenReturn(actor);
        when(store.register(eq(actor), eq("token"), eq("ANDROID"), any())).thenReturn(device);
        when(store.remove(actor, device)).thenReturn(true);
        var controller = new PushDeviceController(store, user, Clock.fixed(now, ZoneOffset.UTC));
        assertThat(controller.register(new PushDeviceController.RegisterDevice("token", "ANDROID")).id()).isEqualTo(device);
        controller.remove(device);
        verify(store).register(actor, "token", "ANDROID", now);
        verify(store).remove(actor, device);
    }

    @Test
    void removalOfAnotherUsersDeviceIsNotSuccessful() {
        PushTokenStore store = mock(PushTokenStore.class);
        CurrentUser user = mock(CurrentUser.class);
        UUID actor = UUID.randomUUID(), device = UUID.randomUUID();
        when(user.id()).thenReturn(actor);
        when(store.remove(actor, device)).thenReturn(false);
        var controller = new PushDeviceController(store, user, Clock.systemUTC());
        assertThatThrownBy(() -> controller.remove(device)).isInstanceOf(ResponseStatusException.class);
    }
}
