package com.tutornet.notification.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.tutornet.notification.application.port.out.PushTokenStore;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class JdbcPushTokenStoreTest {
    @Test
    void reRegistrationRotatesDeviceIdForTheSameToken() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID userId = UUID.randomUUID();
        UUID replacementId = UUID.randomUUID();
        String token = "device-token";
        Instant now = Instant.parse("2026-12-07T10:00:00Z");
        AtomicReference<String> statement = new AtomicReference<>();
        AtomicReference<Object[]> values = new AtomicReference<>();
        doAnswer(invocation -> {
            statement.set(invocation.getArgument(0));
            values.set(invocation.getArgument(1));
            return 1;
        }).when(jdbc).update(anyString(), any(Object[].class));
        when(jdbc.queryForObject("SELECT id FROM notification_push_devices WHERE token=?", UUID.class, token))
                .thenReturn(replacementId);

        UUID registeredId = new JdbcPushTokenStore(jdbc).register(userId, token, "WEB", now);

        assertThat(registeredId).isEqualTo(replacementId);
        assertThat(statement.get()).contains("ON CONFLICT (token) DO UPDATE SET id=EXCLUDED.id");
        assertThat(values.get()[0]).isInstanceOf(UUID.class).isNotEqualTo(replacementId);
    }

    @Test
    void staleCleanupRequiresTheSameDeviceIdOwnerAndToken() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        var registration = new PushTokenStore.TokenRegistration(
                UUID.randomUUID(), UUID.randomUUID(), "device-token");
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(0);

        boolean removed = new JdbcPushTokenStore(jdbc).removeIfCurrent(registration);

        assertThat(removed).isFalse();
        verify(jdbc).update(
                "DELETE FROM notification_push_devices WHERE id=? AND user_id=? AND token=?",
                registration.id(), registration.userId(), registration.token());
    }
}
