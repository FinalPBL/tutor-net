package com.tutornet.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.scheduling.adapter.out.persistence.JdbcSchedulingStore;
import com.tutornet.scheduling.application.port.out.SchedulingStore;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class DatabaseMigrationIT {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine")
            .withDatabaseName("service_db")
            .withUsername("test")
            .withPassword("test");

    @Test
    void relationshipEvidenceCountsOnlyCompletedSessionsAndKeepsParticipantPairsDistinct() throws Exception {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration/core")
                .cleanDisabled(false)
                .load()
                .clean();
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration/core")
                .load()
                .migrate();

        UUID relationship = UUID.randomUUID();
        UUID learner = UUID.randomUUID();
        UUID tutor = UUID.randomUUID();
        try (Connection connection =
                DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
            List<String> statuses = List.of("COMPLETED", "CONFIRMED", "REQUESTED", "DISPUTED");
            for (int index = 0; index < statuses.size(); index++) {
                String status = statuses.get(index);
                UUID availability = UUID.randomUUID();
                String startsAt = "2026-12-03T" + String.format("%02d", 10 + index) + ":00:00Z";
                String endsAt = "2026-12-03T" + String.format("%02d", 11 + index) + ":00:00Z";
                insertAvailability(connection, availability, tutor, startsAt, endsAt);
                insertSession(connection, UUID.randomUUID(), relationship, availability, learner, tutor, status);
            }
            UUID otherAvailability = UUID.randomUUID();
            insertAvailability(connection, otherAvailability, tutor, "2026-12-04T10:00:00Z", "2026-12-04T11:00:00Z");
            insertSession(
                    connection,
                    UUID.randomUUID(),
                    relationship,
                    otherAvailability,
                    UUID.randomUUID(),
                    tutor,
                    "COMPLETED");
        }

        var dataSource =
                new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        var evidenceGroups =
                new JdbcSchedulingStore(new JdbcTemplate(dataSource)).summarizeRelationship(relationship);

        assertThat(evidenceGroups).hasSize(2);
        assertThat(evidenceGroups)
                .anySatisfy(group -> {
                    assertThat(group.learnerUserId()).isEqualTo(learner);
                    assertThat(group.tutorUserId()).isEqualTo(tutor);
                    assertThat(group.completedSessionCount()).isEqualTo(1);
                });
        assertThat(evidenceGroups.stream()
                        .mapToLong(SchedulingStore.RelationshipSessionSummary::completedSessionCount)
                        .sum())
                .isEqualTo(2);
    }

    @Test
    void coreMigrationAppliesOnCleanDatabaseAndNoCapabilityTablesExist() {
        assertThatCode(() -> {
                    Flyway flyway = Flyway.configure()
                            .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                            .locations("classpath:db/migration/core")
                            .cleanDisabled(false)
                            .load();
                    flyway.clean();
                    flyway.migrate();
                })
                .doesNotThrowAnyException();

        Set<String> tableNames = getTableNames();
        assertThat(tableNames)
                .doesNotContain("platform_outbox_event", "platform_inbox_event", "platform_idempotency_record");
    }

    @Test
    void optionalCapabilityMigrationsApplyWhenEnabled() {
        Flyway flyway = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(
                        "classpath:db/migration/core",
                        "classpath:db/migration/optional/idempotency",
                        "classpath:db/migration/optional/outbox",
                        "classpath:db/migration/optional/inbox")
                .cleanDisabled(false)
                .load();

        flyway.clean();
        flyway.migrate();

        Set<String> tableNames = getTableNames();
        assertThat(tableNames).contains("platform_outbox_event", "platform_inbox_event", "platform_idempotency_record");

        assertThatCode(() -> {
                    assertThat(columnNames("platform_idempotency_record"))
                            .contains("operation_scope", "caller_scope", "response_content_type");
                    assertThat(columnNames("platform_outbox_event")).contains("claim_token", "lease_until");
                    assertThat(columnNames("platform_inbox_event")).contains("consumer", "event_id");
                })
                .doesNotThrowAnyException();
    }

    @Test
    void existingInboxV300HistoryAcceptsSnapshotRevisionForwardMigration() throws Exception {
        Flyway beforeSnapshot = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(
                        "classpath:db/migration/core",
                        "classpath:db/migration/optional/idempotency",
                        "classpath:db/migration/optional/outbox",
                        "classpath:db/migration/optional/inbox")
                .target("300")
                .cleanDisabled(false)
                .load();
        beforeSnapshot.clean();
        beforeSnapshot.migrate();

        Flyway afterSnapshot = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(
                        "classpath:db/migration/core",
                        "classpath:db/migration/optional/idempotency",
                        "classpath:db/migration/optional/outbox",
                        "classpath:db/migration/optional/inbox")
                .cleanDisabled(false)
                .load();
        afterSnapshot.migrate();

        assertThat(columnNames("scheduling_search_revisions")).contains("revision");
    }

    @Test
    void legacyV4HistoryRemainsValidWhenCurrentV301IsPresent() throws Exception {
        Flyway legacy = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(
                        "classpath:db/migration/core",
                        "classpath:db/migration/optional/idempotency",
                        "classpath:db/migration/optional/outbox",
                        "classpath:db/migration/optional/inbox")
                .target("4")
                .cleanDisabled(false)
                .load();
        legacy.clean();
        legacy.migrate();

        Flyway current = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(
                        "classpath:db/migration/core",
                        "classpath:db/migration/optional/idempotency",
                        "classpath:db/migration/optional/outbox",
                        "classpath:db/migration/optional/inbox")
                .cleanDisabled(false)
                .load();
        current.migrate();

        assertThat(columnNames("scheduling_search_revisions")).contains("revision");
    }

    @Test
    void idempotencyMigrationAppliesSelectively() {
        Flyway flyway = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration/core", "classpath:db/migration/optional/idempotency")
                .cleanDisabled(false)
                .load();

        flyway.clean();
        flyway.migrate();

        Set<String> tableNames = getTableNames();
        assertThat(tableNames).contains("platform_idempotency_record");
        assertThat(tableNames).doesNotContain("platform_outbox_event", "platform_inbox_event");
    }

    @Test
    void outboxMigrationAppliesSelectively() {
        Flyway flyway = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration/core", "classpath:db/migration/optional/outbox")
                .cleanDisabled(false)
                .load();

        flyway.clean();
        flyway.migrate();

        Set<String> tableNames = getTableNames();
        assertThat(tableNames).contains("platform_outbox_event");
        assertThat(tableNames).doesNotContain("platform_idempotency_record", "platform_inbox_event");
    }

    @Test
    void inboxMigrationAppliesSelectively() {
        Flyway flyway = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration/core", "classpath:db/migration/optional/inbox")
                .cleanDisabled(false)
                .load();

        flyway.clean();
        flyway.migrate();

        Set<String> tableNames = getTableNames();
        assertThat(tableNames).contains("platform_inbox_event");
        assertThat(tableNames).doesNotContain("platform_idempotency_record", "platform_outbox_event");
    }

    @Test
    void idempotencyAndOutboxMigrationsApplyTogether() {
        Flyway flyway = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(
                        "classpath:db/migration/core",
                        "classpath:db/migration/optional/idempotency",
                        "classpath:db/migration/optional/outbox")
                .cleanDisabled(false)
                .load();

        flyway.clean();
        flyway.migrate();

        Set<String> tableNames = getTableNames();
        assertThat(tableNames).contains("platform_idempotency_record", "platform_outbox_event");
        assertThat(tableNames).doesNotContain("platform_inbox_event");
    }

    @Test
    void overlappingActiveSessionsForTutorAreRejectedButCancelledSlotCanBeReused() throws Exception {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration/core")
                .cleanDisabled(false)
                .load()
                .clean();
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration/core")
                .load()
                .migrate();

        try (Connection connection =
                DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
            List<String> activeStatuses = List.of("REQUESTED", "CONFIRMED", "COMPLETED", "DISPUTED");
            for (String existingStatus : activeStatuses) {
                for (String overlappingStatus : activeStatuses) {
                    UUID tutor = UUID.randomUUID();
                    UUID availability = UUID.randomUUID();
                    UUID overlappingAvailability = UUID.randomUUID();
                    insertAvailability(connection, availability, tutor, "2026-12-03T10:00:00Z", "2026-12-03T11:00:00Z");
                    insertAvailability(
                            connection, overlappingAvailability, tutor, "2026-12-03T10:30:00Z", "2026-12-03T11:30:00Z");
                    insertSession(
                            connection,
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            availability,
                            UUID.randomUUID(),
                            tutor,
                            existingStatus);

                    assertThatThrownBy(() -> insertSession(
                                    connection,
                                    UUID.randomUUID(),
                                    UUID.randomUUID(),
                                    overlappingAvailability,
                                    UUID.randomUUID(),
                                    tutor,
                                    overlappingStatus))
                            .as(
                                    "overlapping %s session must conflict with existing %s session",
                                    overlappingStatus, existingStatus)
                            .isInstanceOf(SQLException.class)
                            .hasMessageContaining("ex_scheduling_sessions_tutor_time");
                }
            }

            UUID cancelledTutor = UUID.randomUUID();
            UUID learner = UUID.randomUUID();
            UUID learnerTwo = UUID.randomUUID();
            UUID availability = UUID.randomUUID();
            UUID overlappingAvailability = UUID.randomUUID();
            UUID firstSession = UUID.randomUUID();
            insertAvailability(
                    connection, availability, cancelledTutor, "2026-12-03T10:00:00Z", "2026-12-03T11:00:00Z");
            insertAvailability(
                    connection,
                    overlappingAvailability,
                    cancelledTutor,
                    "2026-12-03T10:30:00Z",
                    "2026-12-03T11:30:00Z");
            insertSession(
                    connection, firstSession, UUID.randomUUID(), availability, learner, cancelledTutor, "REQUESTED");

            try (PreparedStatement cancel = connection.prepareStatement(
                    "UPDATE scheduling_sessions SET status='CANCELLED', cancellation_actor_id=?, cancelled_at=? "
                            + "WHERE id=?")) {
                cancel.setObject(1, learner);
                cancel.setTimestamp(2, java.sql.Timestamp.from(java.time.Instant.parse("2026-12-03T09:30:00Z")));
                cancel.setObject(3, firstSession);
                assertThat(cancel.executeUpdate()).isEqualTo(1);
            }

            assertThatCode(() -> insertSession(
                            connection,
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            overlappingAvailability,
                            learnerTwo,
                            cancelledTutor,
                            "CONFIRMED"))
                    .doesNotThrowAnyException();
        }
    }

    private static void insertAvailability(Connection connection, UUID id, UUID tutor, String startsAt, String endsAt)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("INSERT INTO scheduling_availability"
                + "(id,tutor_user_id,starts_at,ends_at,time_zone,status) VALUES (?,?,?,?,?,?)")) {
            statement.setObject(1, id);
            statement.setObject(2, tutor);
            statement.setTimestamp(3, java.sql.Timestamp.from(java.time.Instant.parse(startsAt)));
            statement.setTimestamp(4, java.sql.Timestamp.from(java.time.Instant.parse(endsAt)));
            statement.setString(5, "UTC");
            statement.setString(6, "ACTIVE");
            statement.executeUpdate();
        }
    }

    private static void insertSession(
            Connection connection,
            UUID id,
            UUID relationship,
            UUID availability,
            UUID learner,
            UUID tutor,
            String status)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("INSERT INTO scheduling_sessions"
                + "(id,relationship_id,availability_id,learner_user_id,tutor_user_id,starts_at,ends_at,time_zone,status,created_at,updated_at)"
                + " SELECT ?,?,?,?,?,starts_at,ends_at,time_zone,?,?,?"
                + " FROM scheduling_availability WHERE id=?")) {
            java.time.Instant now = java.time.Instant.parse("2026-12-03T09:00:00Z");
            statement.setObject(1, id);
            statement.setObject(2, relationship);
            statement.setObject(3, availability);
            statement.setObject(4, learner);
            statement.setObject(5, tutor);
            statement.setString(6, status);
            statement.setTimestamp(7, java.sql.Timestamp.from(now));
            statement.setTimestamp(8, java.sql.Timestamp.from(now));
            statement.setObject(9, availability);
            statement.executeUpdate();
        }
    }

    private Set<String> getTableNames() {
        Set<String> tableNames = new HashSet<>();
        assertThatCode(() -> {
                    try (Connection conn = DriverManager.getConnection(
                                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                            ResultSet rs = conn.getMetaData().getTables(null, "public", "%", new String[] {"TABLE"})) {
                        while (rs.next()) {
                            tableNames.add(rs.getString("TABLE_NAME").toLowerCase());
                        }
                    }
                })
                .doesNotThrowAnyException();
        return tableNames;
    }

    private Set<String> columnNames(String tableName) throws Exception {
        Set<String> names = new HashSet<>();
        try (Connection conn = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                ResultSet rs = conn.getMetaData().getColumns(null, "public", tableName, "%")) {
            while (rs.next()) {
                names.add(rs.getString("COLUMN_NAME").toLowerCase());
            }
        }
        return names;
    }
}
