package com.tutornet.marketplace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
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
    void outboxBridgeRepairsCoreOnlyStartupWithoutChangingHistory() {
        Flyway coreOnly = flyway("classpath:db/migration/core");
        coreOnly.clean();
        coreOnly.migrate();

        Flyway oldStartup = flyway("classpath:db/migration/core", "classpath:db/migration/optional/outbox");
        assertThatThrownBy(oldStartup::migrate).isInstanceOf(FlywayException.class);

        Flyway bridge = configuredFlyway(true);
        bridge.migrate();

        assertThat(getTableNames()).contains("platform_outbox_event");
        assertThat(appliedVersions(bridge)).contains("406").doesNotContain("200");
    }

    @Test
    void outboxBridgeKeepsAppliedLegacyMigrationAndRowsUnchanged() throws Exception {
        Flyway legacy = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration/core", "classpath:db/migration/optional/outbox")
                .cleanDisabled(false)
                .outOfOrder(true)
                .load();
        legacy.clean();
        legacy.migrate();

        int checksumBefore = checksum("200");
        insertOutboxRow();
        int rowsBefore = outboxRowCount();

        Flyway bridge = configuredFlyway(true);
        bridge.migrate();

        assertThat(checksum("200")).isEqualTo(checksumBefore);
        assertThat(outboxRowCount()).isEqualTo(rowsBefore);
        assertThat(appliedVersions(bridge)).contains("200", "406");
    }

    @Test
    void outboxBridgeFailsClosedForHistoryOutsideCurrentSchema() throws Exception {
        Flyway coreOnly = flyway("classpath:db/migration/core");
        coreOnly.clean();
        coreOnly.migrate();
        try (Connection conn = connection(); var statement = conn.createStatement()) {
            statement.execute("CREATE SCHEMA shadow_history");
            statement.execute("CREATE TABLE shadow_history.flyway_schema_history (version VARCHAR(50))");
        }

        assertThatThrownBy(() -> configuredFlyway(true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("history schema is ambiguous");
    }

    private Flyway flyway(String... locations) {
        return Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(locations)
                .cleanDisabled(false)
                .load();
    }

    private Flyway configuredFlyway(boolean outboxEnabled) {
        DriverManagerDataSource dataSource =
                new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        var configuration = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .cleanDisabled(false);
        new com.tutornet.marketplace.platform.configuration.FlywayCapabilityConfiguration()
                .flywayCapabilityCustomizer(dataSource, false, outboxEnabled, false)
                .customize(configuration);
        return configuration.load();
    }

    private Set<String> appliedVersions(Flyway flyway) {
        Set<String> versions = new HashSet<>();
        for (var migration : flyway.info().applied()) {
            versions.add(migration.getVersion().getVersion());
        }
        return versions;
    }

    private Connection connection() throws Exception {
        return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }

    private int checksum(String version) throws Exception {
        try (Connection conn = connection();
                var statement = conn.prepareStatement("SELECT checksum FROM flyway_schema_history WHERE version=?")) {
            statement.setString(1, version);
            try (var result = statement.executeQuery()) {
                assertThat(result.next()).isTrue();
                return result.getInt(1);
            }
        }
    }

    private void insertOutboxRow() throws Exception {
        try (Connection conn = connection();
                var statement = conn.prepareStatement(
                        "INSERT INTO platform_outbox_event "
                                + "(id, topic, event_type, event_version, payload, created_at) "
                                + "VALUES (?, 'test.topic', 'test.event', 1, '{}', now())")) {
            statement.setObject(1, UUID.randomUUID());
            statement.executeUpdate();
        }
    }

    private int outboxRowCount() throws Exception {
        try (Connection conn = connection();
                var statement = conn.createStatement();
                var result = statement.executeQuery("SELECT COUNT(*) FROM platform_outbox_event")) {
            assertThat(result.next()).isTrue();
            return result.getInt(1);
        }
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
}
