package com.tutornet.notification.feature;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tutornet.notification.adapter.in.web.CurrentUser;
import com.tutornet.notification.adapter.in.web.DevicePresenceController;
import com.tutornet.notification.application.usecase.DevicePresenceService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DevicePresenceControllerTest {
    @Test
    void presenceUpdateUsesAuthenticatedActorAndPathScopedDeviceSession() throws Exception {
        var presence = mock(DevicePresenceService.class);
        var user = mock(CurrentUser.class);
        UUID actor = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        UUID conversation = UUID.randomUUID();
        when(user.id()).thenReturn(actor);
        var mvc = MockMvcBuilders.standaloneSetup(new DevicePresenceController(presence, user))
                .build();

        mvc.perform(put("/api/v1/notifications/devices/{device}/presence/{session}", device, session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activeConversationId\":\"" + conversation + "\"}"))
                .andExpect(status().isNoContent());

        verify(presence).update(actor, device, session, conversation);
        verify(user).id();
    }

    @Test
    void sessionCloseClearsOnlyThatAuthenticatedDevicesSession() throws Exception {
        var presence = mock(DevicePresenceService.class);
        var user = mock(CurrentUser.class);
        UUID actor = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        when(user.id()).thenReturn(actor);
        var mvc = MockMvcBuilders.standaloneSetup(new DevicePresenceController(presence, user))
                .build();

        mvc.perform(delete("/api/v1/notifications/devices/{device}/presence/{session}", device, session))
                .andExpect(status().isNoContent());

        verify(presence).clear(actor, device, session);
    }
}
