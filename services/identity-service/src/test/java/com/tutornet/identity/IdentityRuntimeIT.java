package com.tutornet.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.identity.application.port.in.FindEmailIdentifier;
import com.tutornet.identity.authentication.application.PasswordService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.datasource.url=${IDENTITY_TEST_DATABASE_URL}",
            "spring.datasource.username=${IDENTITY_TEST_DATABASE_USERNAME}",
            "spring.datasource.password=${IDENTITY_TEST_DATABASE_PASSWORD}",
            "platform.security.mode=DENY_ALL",
            "logging.file.name=target/test-logs/runtime.log"
        })
@EnabledIfEnvironmentVariable(named = "IDENTITY_TEST_DATABASE_URL", matches = ".+")
class IdentityRuntimeIT {
    @Value("${local.server.port}")
    private int port;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private FindEmailIdentifier lookup;

    @Autowired
    private PasswordService passwords;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void runtimeWiresIdentityAndPlatformOnPostgres() throws Exception {
        assertThat(context.getBeansOfType(Clock.class)).hasSize(1);
        assertThat(lookup.findByEmail("nobody@example.com")).isEmpty();
        assertThat(passwords.encodeNewPassword("runtime test passphrase").hash())
                .startsWith("$2a$12$");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM roles", Integer.class))
                .isEqualTo(3);
        assertThat(jdbc.queryForList("SELECT tablename FROM pg_tables WHERE schemaname='public'", String.class))
                .doesNotContain("platform_outbox_event", "platform_inbox_event", "platform_idempotency_record");
        try (var client = HttpClient.newHttpClient()) {
            var health = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(health.statusCode()).isEqualTo(200);
            assertThat(health.body()).contains("UP");
            var denied = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/private"))
                            .header("X-Request-Id", "identity-runtime-test")
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(denied.statusCode()).isEqualTo(401);
            assertThat(denied.headers().firstValue("Content-Type").orElse("")).contains("application/problem+json");
            assertThat(denied.body()).contains("UNAUTHORIZED", "identity-runtime-test");
        }
    }
}
