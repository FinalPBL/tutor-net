package com.tutornet.identity.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.identity.adapter.out.persistence.JdbcIdentityStore;
import com.tutornet.identity.domain.ActionToken;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class EmailFirstRegistrationMigrationIT {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Test
    void upgradeInvalidatesLegacyVerificationWithoutDeletingIdentitiesOrResetTokens() {
        var source = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        Flyway.configure()
                .dataSource(source)
                .locations("classpath:db/migration/core", "classpath:db/migration/identity")
                .target("20")
                .load()
                .migrate();
        var jdbc = new JdbcTemplate(source);
        var store = new JdbcIdentityStore(jdbc, UUID::randomUUID);
        var now = Instant.parse("2026-11-24T00:00:00Z");
        var user = new TransactionTemplate(new DataSourceTransactionManager(source)).execute(status -> {
            var account = store.register("legacy@example.test", "legacy-password-hash", now)
                    .account();
            store.addAction(
                    new ActionToken("a".repeat(64), account.userId(), "VERIFY_EMAIL", 1, now.plusSeconds(86400), false),
                    now);
            store.addAction(
                    new ActionToken("b".repeat(64), account.userId(), "RESET_PASSWORD", 1, now.plusSeconds(900), false),
                    now);
            return account;
        });
        Flyway.configure()
                .dataSource(source)
                .locations("classpath:db/migration/core", "classpath:db/migration/identity")
                .load()
                .migrate();
        assertThat(store.action("a".repeat(64)).orElseThrow().consumed()).isTrue();
        assertThat(store.action("b".repeat(64)).orElseThrow().consumed()).isFalse();
        assertThat(store.findUser(user.userId()).orElseThrow().verified()).isFalse();
        assertThat(store.findUser(user.userId()).orElseThrow().passwordHash()).isEqualTo("legacy-password-hash");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM identity_pending_registrations", Long.class))
                .isZero();
    }
}
