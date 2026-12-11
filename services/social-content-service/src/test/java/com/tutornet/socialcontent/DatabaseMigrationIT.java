package com.tutornet.socialcontent;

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

@Testcontainers
class DatabaseMigrationIT {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine")
            .withDatabaseName("service_db")
            .withUsername("test")
            .withPassword("test");

    @Test
    void coreMigrationAppliesOnCleanDatabaseAndNoCapabilityTablesExist() throws Exception {
        assertThatCode(() -> {
                    try {
                        Flyway flyway = Flyway.configure()
                                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                                .locations("classpath:db/migration/core")
                                .cleanDisabled(false)
                                .load();
                        flyway.clean();
                        flyway.migrate();
                    } catch (Throwable failure) {
                        printFlywayResourceContext(failure);
                        throw failure;
                    }
                })
                .doesNotThrowAnyException();

        Set<String> tableNames = getTableNames();
        assertThat(tableNames).contains("posts", "comments", "post_likes");
        assertThat(tableNames).doesNotContain("outbox_events");
        assertThat(columnNames("posts"))
                .contains("id", "author_user_id", "content", "image_object_key", "status", "created_at", "updated_at");
        assertThat(columnNames("comments"))
                .contains("id", "post_id", "author_user_id", "content", "status", "created_at", "updated_at");
        assertThat(columnNames("post_likes")).contains("post_id", "user_id", "created_at");
        assertThat(primaryKeyColumns("posts")).containsExactly("id");
        assertThat(primaryKeyColumns("comments")).containsExactly("id");
        assertThat(primaryKeyColumns("post_likes")).containsExactly("post_id", "user_id");
        assertThat(referencedTables("comments")).containsExactly("posts");
        assertThat(referencedTables("post_likes")).containsExactly("posts");
        assertThat(tableNames)
                .doesNotContain("platform_outbox_event", "platform_inbox_event", "platform_idempotency_record");
    }

    private static void printFlywayResourceContext(Throwable failure) {
        ClassLoader threadLoader = Thread.currentThread().getContextClassLoader();
        ClassLoader testLoader = DatabaseMigrationIT.class.getClassLoader();
        System.err.println("Flyway migration failure: " + failure);
        System.err.println("Flyway migration failure cause: " + failure.getCause());
        System.err.println("Thread context classloader: " + threadLoader);
        System.err.println("Test classloader: " + testLoader);
        System.err.println(
                "Thread resource URL: " + threadLoader.getResource("db/migration/core/V3__moderation_audit.sql"));
        System.err.println("Test resource URL: "
                + DatabaseMigrationIT.class.getResource("/db/migration/core/V3__moderation_audit.sql"));
        System.err.println("Flyway classloader: " + Flyway.class.getClassLoader());
        System.err.println(
                "Flyway code source: " + Flyway.class.getProtectionDomain().getCodeSource());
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

    private java.util.List<String> primaryKeyColumns(String tableName) throws Exception {
        try (Connection conn = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                ResultSet rs = conn.getMetaData().getPrimaryKeys(null, "public", tableName)) {
            java.util.Map<Short, String> columns = new java.util.TreeMap<>();
            while (rs.next())
                columns.put(rs.getShort("KEY_SEQ"), rs.getString("COLUMN_NAME").toLowerCase());
            return java.util.List.copyOf(columns.values());
        }
    }

    private java.util.List<String> referencedTables(String tableName) throws Exception {
        try (Connection conn = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                ResultSet rs = conn.getMetaData().getImportedKeys(null, "public", tableName)) {
            Set<String> tables = new java.util.TreeSet<>();
            while (rs.next()) tables.add(rs.getString("PKTABLE_NAME").toLowerCase());
            return java.util.List.copyOf(tables);
        }
    }
}
