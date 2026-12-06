package com.tutornet.socialgraph;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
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
                .contains("follows", "connections", "social_graph_edge_revision")
                .doesNotContain("platform_outbox_event", "platform_inbox_event", "platform_idempotency_record");
    }

    @Test
    void projectionRevisionMigrationBackfillsExistingRelationships() throws Exception {
        UUID a = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID b = UUID.fromString("80000000-0000-0000-0000-000000000002");
        Flyway throughSocialGraph = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration/core")
                .target(MigrationVersion.fromVersion("2"))
                .cleanDisabled(false)
                .load();
        throughSocialGraph.clean();
        throughSocialGraph.migrate();

        try (Connection connection = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                Statement statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO follows VALUES ('" + a + "', '" + b + "', now())");
            statement.executeUpdate("INSERT INTO connections VALUES ('" + a + "', '" + b + "', now())");
        }

        Flyway latest = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration/core")
                .cleanDisabled(false)
                .load();
        latest.migrate();

        try (Connection connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
            assertProjectionRevision(connection, "FOLLOW", a, b);
            assertProjectionRevision(connection, "CONNECTION", a, b);
        }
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

    private void assertProjectionRevision(Connection connection, String edgeType, UUID a, UUID b)
            throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT revision, edge_exists FROM social_graph_edge_revision "
                        + "WHERE edge_type = ? AND user_a_id = ? AND user_b_id = ?")) {
            statement.setString(1, edgeType);
            statement.setObject(2, a);
            statement.setObject(3, b);
            try (ResultSet result = statement.executeQuery()) {
                assertThat(result.next()).isTrue();
                assertThat(result.getLong("revision")).isEqualTo(1L);
                assertThat(result.getBoolean("edge_exists")).isTrue();
                assertThat(result.next()).isFalse();
            }
        }
    }
}
