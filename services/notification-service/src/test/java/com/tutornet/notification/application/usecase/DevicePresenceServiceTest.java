package com.tutornet.notification.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.tutornet.notification.application.port.out.DevicePresenceStore;
import com.tutornet.notification.application.port.out.PushTokenStore;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DevicePresenceServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-13T00:00:00Z");

    @Test
    void recordsSessionViewOnlyForAuthenticatedOwnersDevice() {
        var tokens = mock(PushTokenStore.class);
        var presence = mock(DevicePresenceStore.class);
        var service = new DevicePresenceService(tokens, presence, Clock.fixed(NOW, ZoneOffset.UTC));
        UUID user = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        UUID conversation = UUID.randomUUID();
        when(tokens.ownsDevice(user, device)).thenReturn(true);

        service.update(user, device, session, conversation);

        verify(presence).update(user, device, session, conversation, NOW);
    }

    @Test
    void rejectsPresenceUpdatesForDevicesNotOwnedByAuthenticatedUser() {
        var tokens = mock(PushTokenStore.class);
        var presence = mock(DevicePresenceStore.class);
        var service = new DevicePresenceService(tokens, presence, Clock.fixed(NOW, ZoneOffset.UTC));
        UUID user = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        when(tokens.ownsDevice(user, device)).thenReturn(false);

        assertThatThrownBy(() -> service.update(user, device, UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(DevicePresenceService.DeviceNotOwnedException.class);
        verifyNoInteractions(presence);
    }

    @Test
    void clearsOnlyTheSpecifiedSessionAndStillRequiresDeviceOwnership() {
        var tokens = mock(PushTokenStore.class);
        var presence = mock(DevicePresenceStore.class);
        var service = new DevicePresenceService(tokens, presence, Clock.fixed(NOW, ZoneOffset.UTC));
        UUID user = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        when(tokens.ownsDevice(user, device)).thenReturn(true);

        service.clear(user, device, session);

        verify(presence).update(user, device, session, null, NOW);
    }
}
