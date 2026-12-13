package com.tutornet.notification.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.tutornet.notification.application.port.out.PushTokenStore;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class JdbcPushTokenStoreTest {
    @Test
    void reRegistrationRotatesDeviceIdForTheSameToken() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID userId = UUID.randomUUID();
        UUID previousId = UUID.randomUUID();
        String token = "device-token";
        Instant now = Instant.parse("2026-12-07T10:00:00Z");
        AtomicReference<String> statement = new AtomicReference<>();
        AtomicReference<Object[]> values = new AtomicReference<>();
        doAnswer(invocation -> {
                    Object[] arguments = invocation.getArguments();
                    statement.set((String) arguments[0]);
                    values.set(Arrays.copyOfRange(arguments, 2, arguments.length));
                    return values.get()[0];
                })
                .when(jdbc)
                .queryForObject(anyString(), eq(UUID.class), any(Object[].class));

        UUID registeredId = new JdbcPushTokenStore(jdbc).register(userId, token, "WEB", now);

        assertThat(registeredId).isEqualTo(values.get()[0]).isNotEqualTo(previousId);
        assertThat(statement.get()).contains("ON CONFLICT (token) DO UPDATE SET id=EXCLUDED.id");
        assertThat(statement.get()).contains("user_id=EXCLUDED.user_id");
        assertThat(statement.get()).contains("RETURNING id");
        assertThat(values.get()).hasSize(6);
        assertThat(values.get()[0]).isInstanceOf(UUID.class);
        assertThat(values.get()[1]).isEqualTo(userId);
        assertThat(values.get()[2]).isEqualTo(token);
        assertThat(values.get()[3]).isEqualTo("WEB");
        verify(jdbc, times(1)).queryForObject(anyString(), eq(UUID.class), any(Object[].class));
        verifyNoMoreInteractions(jdbc);
    }

    @Test
    void staleCleanupRequiresTheSameDeviceIdOwnerAndToken() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        var registration = new PushTokenStore.TokenRegistration(UUID.randomUUID(), UUID.randomUUID(), "device-token");
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(0);

        boolean removed = new JdbcPushTokenStore(jdbc).removeIfCurrent(registration);

        assertThat(removed).isFalse();
        verify(jdbc)
                .update(
                        "DELETE FROM notification_push_devices WHERE id=? AND user_id=? AND token=?",
                        registration.id(),
                        registration.userId(),
                        registration.token());
    }

    @Test
    void presenceOwnershipLookupRequiresBothAuthenticatedUserAndDeviceId() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID userId = UUID.randomUUID();
        UUID deviceId = UUID.randomUUID();
        when(jdbc.queryForObject(anyString(), eq(Boolean.class), eq(deviceId), eq(userId)))
                .thenReturn(true);

        assertThat(new JdbcPushTokenStore(jdbc).ownsDevice(userId, deviceId)).isTrue();

        verify(jdbc)
                .queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM notification_push_devices WHERE id=? AND user_id=?)",
                        Boolean.class,
                        deviceId,
                        userId);
    }
}
