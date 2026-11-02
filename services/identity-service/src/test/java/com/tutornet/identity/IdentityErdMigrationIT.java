package com.tutornet.identity;

import static org.assertj.core.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class IdentityErdMigrationIT {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    private Flyway flyway(String target) {
        var config = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(
                        "classpath:db/migration/core",
                        "classpath:db/migration/identity",
                        "classpath:db/migration/optional/identity-outbox")
                .cleanDisabled(false);
        if (target != null) config.target(target);
        return config.load();
    }

    @Test
    void upgradesExistingDataWithoutChangingProtectedTables() throws Exception {
        flyway("15").clean();
        flyway("15").migrate();
        var jdbc = new JdbcTemplate(
                new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()));
        UUID user = UUID.randomUUID(), account = UUID.randomUUID();
        jdbc.update("INSERT INTO users(id,status,created_at,updated_at) VALUES (?,'ACTIVE',now(),now())", user);
        jdbc.update(
                "INSERT INTO accounts(id,user_id,provider,created_at,updated_at) VALUES (?,?,'LOCAL',now(),now())",
                account,
                user);
        jdbc.update(
                "INSERT INTO account_identifiers(id,account_id,identifier_type,identifier_value,identifier_normalized,created_at) VALUES (?,?,'EMAIL','test@example.test','test@example.test','2026-01-01Z')",
                UUID.randomUUID(),
                account);
        jdbc.update("INSERT INTO user_roles SELECT ?,id,'2026-01-02Z' FROM roles WHERE code='LEARNER'", user);
        jdbc.update(
                "INSERT INTO identity_refresh_tokens(token_hash,user_id,family_id,auth_version,expires_at,created_at) VALUES (?,?,?,1,now()+interval '1 day',now())",
                "a".repeat(64),
                user,
                UUID.randomUUID());
        var before = jdbc.queryForList("SELECT * FROM identity_refresh_tokens");
        var protectedColumns = jdbc.queryForList(
                "SELECT table_name,column_name,data_type,character_maximum_length,is_nullable FROM information_schema.columns WHERE table_schema='public' AND table_name IN ('identity_refresh_tokens','identity_action_tokens','identity_email_changes','identity_security_audit') ORDER BY table_name,ordinal_position");
        flyway("17").migrate();
        assertThat(jdbc.queryForList("SELECT * FROM identity_refresh_tokens")).isEqualTo(before);
        assertThat(
                        jdbc.queryForList(
                                "SELECT table_name,column_name,data_type,character_maximum_length,is_nullable FROM information_schema.columns WHERE table_schema='public' AND table_name IN ('identity_refresh_tokens','identity_action_tokens','identity_email_changes','identity_security_audit') ORDER BY table_name,ordinal_position"))
                .isEqualTo(protectedColumns);
        assertThat(jdbc.queryForObject(
                        "SELECT updated_at=created_at FROM account_identifiers WHERE account_id=?",
                        Boolean.class,
                        account))
                .isTrue();
        assertThat(jdbc.queryForObject(
                        "SELECT granted_at='2026-01-02Z'::timestamptz FROM user_roles WHERE user_id=?",
                        Boolean.class,
                        user))
                .isTrue();
        assertThat(jdbc.queryForObject(
                        "SELECT data_type FROM information_schema.columns WHERE table_schema='public' AND table_name='users' AND column_name='auth_version'",
                        String.class))
                .isEqualTo("bigint");
        assertThat(jdbc.queryForList(
                        "SELECT column_name FROM information_schema.columns WHERE table_schema='public' AND table_name='outbox_events' ORDER BY ordinal_position",
                        String.class))
                .containsExactly(
                        "id",
                        "aggregate_type",
                        "aggregate_id",
                        "event_type",
                        "event_version",
                        "payload",
                        "correlation_id",
                        "causation_id",
                        "occurred_at",
                        "published_at");
        assertThat(jdbc.queryForObject("SELECT to_regclass('identity_admin_guard') IS NULL", Boolean.class))
                .isTrue();
        assertThat(jdbc.queryForObject("SELECT to_regclass('platform_outbox_event') IS NULL", Boolean.class))
                .isTrue();
        String reference;
        try (var input = getClass().getResourceAsStream("/reference/identity-erd.sql")) {
            reference = new String(
                    java.util.Objects.requireNonNull(input).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        jdbc.execute("CREATE SCHEMA erd_reference; SET search_path=erd_reference; " + reference
                + " SET search_path=public;");
        for (String table : List.of(
                "users",
                "accounts",
                "account_identifiers",
                "password_credentials",
                "roles",
                "permissions",
                "user_roles",
                "role_permissions",
                "outbox_events")) {
            String columns =
                    "SELECT column_name,data_type,character_maximum_length,is_nullable FROM information_schema.columns WHERE table_schema=? AND table_name=? ORDER BY column_name";
            assertThat(jdbc.queryForList(columns, "public", table))
                    .as(table + " columns")
                    .isEqualTo(jdbc.queryForList(columns, "erd_reference", table));
        }
        for (String table : List.of("account_identifiers", "permissions")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE updated_at IS NULL", Long.class))
                    .isZero();
        }

        flyway(null).migrate();
        // Widening INTEGER to BIGINT keeps every value; compare as text since JDBC now returns Long.
        assertThat(jdbc.queryForList("SELECT token_hash,auth_version::text FROM identity_refresh_tokens"))
                .hasSize(before.size())
                .allSatisfy(row -> assertThat(row.get("auth_version")).isEqualTo("1"));
        assertThat(jdbc.queryForList(
                        "SELECT data_type FROM information_schema.columns WHERE table_schema='public' AND column_name='auth_version' AND table_name IN ('identity_refresh_tokens','identity_action_tokens','identity_email_changes')",
                        String.class))
                .containsExactly("bigint", "bigint", "bigint");
        assertThat(jdbc.queryForList(
                        "SELECT indexname FROM pg_indexes WHERE schemaname='public' AND indexname IN ('idx_identity_refresh_expires','idx_identity_action_expires')",
                        String.class))
                .hasSize(2);
    }
}
