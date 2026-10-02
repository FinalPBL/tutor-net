package com.tutornet.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.Set;
import org.flywaydb.core.Flyway;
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

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void identityMigrationWorksWithOptionalCapabilities(boolean enabled) {
        var config = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .cleanDisabled(false);
        new com.tutornet.identity.platform.configuration.FlywayCapabilityConfiguration()
                .flywayCapabilityCustomizer(enabled, enabled, enabled)
                .customize(config);
        Flyway flyway = config.load();
        flyway.clean();
        flyway.migrate();
        assertThatCode(flyway::validate).doesNotThrowAnyException();
        assertThat(getTableNames())
                .contains(
                        "users",
                        "accounts",
                        "account_identifiers",
                        "password_credentials",
                        "roles",
                        "permissions",
                        "user_roles",
                        "role_permissions");
        if (enabled)
            assertThat(getTableNames())
                    .contains("platform_outbox_event", "platform_inbox_event", "platform_idempotency_record");
        else
            assertThat(getTableNames())
                    .doesNotContain("platform_outbox_event", "platform_inbox_event", "platform_idempotency_record");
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
