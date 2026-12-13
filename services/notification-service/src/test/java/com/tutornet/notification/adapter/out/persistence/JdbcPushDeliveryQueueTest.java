package com.tutornet.notification.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.notification.domain.Notification;
import com.tutornet.notification.platform.id.IdGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import tools.jackson.databind.ObjectMapper;

class JdbcPushDeliveryQueueTest {
    private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");

    @Test
    void claimsUseDatabaseLockAndLeaseAndCompletionIsFencedByClaimToken() {
        var jdbc = new RecordingJdbcTemplate();
        IdGenerator ids = UUID::randomUUID;
        var queue = new JdbcPushDeliveryQueue(jdbc, new ObjectMapper(), ids);

        assertThat(queue.claimNext(NOW, Duration.ofMinutes(5))).isEmpty();
        String claimSql = jdbc.queries.getFirst();
        assertThat(claimSql)
                .contains("FOR UPDATE SKIP LOCKED")
                .contains("d.status='PROCESSING' AND d.lease_until <= ?")
                .contains("claim_token=?")
                .contains("lease_until=?");

        var claim = new com.tutornet.notification.application.port.out.PushDeliveryClaim(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                5,
                new Notification(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        Notification.Type.OFFER_ACCEPTED,
                        "Title",
                        "Body",
                        java.util.Map.of(),
                        "marketplace-service",
                        "marketplace.offer.accepted",
                        UUID.randomUUID(),
                        null,
                        NOW));
        assertThat(queue.markAccepted(claim, NOW)).isTrue();
        assertThat(jdbc.updates.getLast())
                .contains("WHERE notification_id=? AND status='PROCESSING' AND claim_token=?");
    }

    private static final class RecordingJdbcTemplate extends JdbcTemplate {
        private final List<String> queries = new ArrayList<>();
        private final List<String> updates = new ArrayList<>();

        @Override
        public int update(String sql, Object... args) {
            updates.add(sql);
            return 1;
        }

        @Override
        public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args) {
            queries.add(sql);
            return List.of();
        }
    }
}
