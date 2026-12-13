package com.tutornet.notification.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tutornet.notification.adapter.in.web.CurrentUser;
import com.tutornet.notification.adapter.in.web.PushDeviceController;
import com.tutornet.notification.application.port.out.PushTokenStore;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

class PushDeviceControllerTest {
    @Test
    void registrationSerializesTheAuthenticatedUsersDeviceId() throws Exception {
        PushTokenStore store = mock(PushTokenStore.class);
        CurrentUser user = mock(CurrentUser.class);
        UUID actor = UUID.fromString("11111111-1111-4111-8111-111111111111");
        UUID device = UUID.fromString("22222222-2222-4222-8222-222222222222");
        when(user.id()).thenReturn(actor);
        when(store.register(eq(actor), eq("token"), eq("WEB"), any())).thenReturn(device);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new PushDeviceController(store, user))
                .build();

        mvc.perform(post("/api/v1/notifications/devices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"token\",\"platform\":\"WEB\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("22222222-2222-4222-8222-222222222222"));

        verify(store).register(eq(actor), eq("token"), eq("WEB"), any());
        verify(user).id();
    }

    @Test
    void registrationAndRemovalAlwaysUseAuthenticatedUser() {
        PushTokenStore store = mock(PushTokenStore.class);
        CurrentUser user = mock(CurrentUser.class);
        UUID actor = UUID.randomUUID(), device = UUID.randomUUID();
        when(user.id()).thenReturn(actor);
        when(store.register(eq(actor), eq("token"), eq("ANDROID"), any())).thenReturn(device);
        when(store.remove(actor, device)).thenReturn(true);
        var controller = new PushDeviceController(store, user);
        assertThat(controller
                        .register(new PushDeviceController.RegisterDevice("token", "ANDROID"))
                        .id())
                .isEqualTo(device);
        controller.remove(device);
        verify(store).register(eq(actor), eq("token"), eq("ANDROID"), any());
        verify(store).remove(actor, device);
    }

    @Test
    void removalOfAnotherUsersDeviceIsNotSuccessful() {
        PushTokenStore store = mock(PushTokenStore.class);
        CurrentUser user = mock(CurrentUser.class);
        UUID actor = UUID.randomUUID(), device = UUID.randomUUID();
        when(user.id()).thenReturn(actor);
        when(store.remove(actor, device)).thenReturn(false);
        var controller = new PushDeviceController(store, user);
        assertThatThrownBy(() -> controller.remove(device)).isInstanceOf(ResponseStatusException.class);
    }
}
