package com.tutornet.notification.adapter.out.persistence;

import com.tutornet.notification.application.port.out.PushTokenStore;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPushTokenStore implements PushTokenStore {
    private final JdbcTemplate jdbc;

    public JdbcPushTokenStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UUID register(UUID userId, String token, String platform, Instant now) {
        UUID id = UUID.randomUUID();
        return jdbc.queryForObject(
                """
                INSERT INTO notification_push_devices(id,user_id,token,platform,created_at,updated_at)
                VALUES (?,?,?,?,?,?) ON CONFLICT (token) DO UPDATE SET id=EXCLUDED.id,
                user_id=EXCLUDED.user_id, platform=EXCLUDED.platform, updated_at=EXCLUDED.updated_at
                RETURNING id
                """, UUID.class, id, userId, token, platform, Timestamp.from(now), Timestamp.from(now));
    }

    @Override
    public boolean remove(UUID userId, UUID deviceId) {
        return jdbc.update("DELETE FROM notification_push_devices WHERE id=? AND user_id=?", deviceId, userId) == 1;
    }

    @Override
    public boolean ownsDevice(UUID userId, UUID deviceId) {
        Boolean owned = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM notification_push_devices WHERE id=? AND user_id=?)",
                Boolean.class,
                deviceId,
                userId);
        return Boolean.TRUE.equals(owned);
    }

    @Override
    public boolean removeIfCurrent(TokenRegistration registration) {
        return jdbc.update(
                        "DELETE FROM notification_push_devices WHERE id=? AND user_id=? AND token=?",
                        registration.id(),
                        registration.userId(),
                        registration.token())
                == 1;
    }

    @Override
    public List<TokenRegistration> registrationsFor(UUID userId) {
        return jdbc.query(
                "SELECT id, user_id, token FROM notification_push_devices WHERE user_id=?",
                (r, n) -> new TokenRegistration(
                        r.getObject("id", UUID.class), r.getObject("user_id", UUID.class), r.getString("token")),
                userId);
    }
}
