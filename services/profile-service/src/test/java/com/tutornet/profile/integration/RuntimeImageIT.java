package com.tutornet.profile.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.startupcheck.OneShotStartupCheckStrategy;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.images.builder.Transferable;

class RuntimeImageIT {
    private static final ImageFromDockerfile IMAGE = new ImageFromDockerfile()
            .withFileFromPath("Dockerfile", Path.of("Dockerfile"))
            .withFileFromPath(
                    "target/profile-service-0.1.0-SNAPSHOT.jar", Path.of("target/profile-service-0.1.0-SNAPSHOT.jar"));

    @Test
    void packagedRuntimeValidatesPngJpegAndPdfAsNonRoot() throws Exception {
        try (var runtime = new GenericContainer<>(IMAGE)
                .withCreateContainerCmdModifier(cmd -> cmd.withEntrypoint(
                        "/bin/sh",
                        "-ec",
                        "test $(id -u) = 65532; exec java -Djava.awt.headless=true -Dloader.path=/checks "
                                + "-Dloader.main=com.tutornet.profile.support.RuntimeFileProbe "
                                + "-cp /app/app.jar org.springframework.boot.loader.launch.PropertiesLauncher"))
                .withStartupCheckStrategy(new OneShotStartupCheckStrategy().withTimeout(Duration.ofSeconds(60)))) {
            String prefix = "com/tutornet/profile/support/RuntimeFileProbe";
            for (String suffix : new String[] {".class", "$Fixture.class"}) {
                runtime.withCopyToContainer(
                        Transferable.of(
                                java.nio.file.Files.readAllBytes(Path.of("target/test-classes", prefix + suffix))),
                        "/checks/" + prefix + suffix);
            }
            runtime.start();
            assertThat(runtime.getLogs()).contains("RUNTIME_FILE_PROBE_PASS Java=21.");
        }
    }

    @Test
    void packagedApplicationStartsWithDatabaseAndKafka() throws Exception {
        try (var network = org.testcontainers.containers.Network.newNetwork();
                var database = new org.testcontainers.postgresql.PostgreSQLContainer("postgres:17")
                        .withNetwork(network)
                        .withNetworkAliases("database")
                        .withDatabaseName("runtime_profile")
                        .withUsername("test")
                        .withPassword("test");
                var kafka = new org.testcontainers.kafka.KafkaContainer("apache/kafka:4.1.0")
                        .withNetwork(network)
                        .withNetworkAliases("kafka")
                        .withListener("kafka:19092")) {
            database.start();
            kafka.start();
            try (var app = new GenericContainer<>(IMAGE)
                    .withNetwork(network)
                    .withEnv("DB_URL", "jdbc:postgresql://database:5432/runtime_profile")
                    .withEnv("DB_USERNAME", "test")
                    .withEnv("DB_PASSWORD", "test")
                    .withEnv("KAFKA_BOOTSTRAP_SERVERS", "kafka:19092")
                    .withEnv("SECURITY_MODE", "JWT")
                    .withEnv("JWT_ISSUER_URI", "http://identity.invalid")
                    .withEnv("IDENTITY_BASE_URL", "http://identity.invalid")
                    .withEnv("IDENTITY_ISSUER", "http://identity.invalid")
                    .withEnv("IDENTITY_JWKS_URI", "http://identity.invalid/.well-known/jwks.json")
                    .withEnv("IDENTITY_CLIENT_ID", "test")
                    .withEnv("IDENTITY_CLIENT_SECRET", "test-only")
                    .withEnv("MINIO_ENDPOINT", "http://storage.invalid:9000")
                    .withEnv("MINIO_ACCESS_KEY", "test")
                    .withEnv("MINIO_SECRET_KEY", "test-only")
                    .withExposedPorts(8080)
                    .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/actuator/health")
                            .forStatusCode(200)
                            .withStartupTimeout(Duration.ofSeconds(120)))) {
                app.start();
                assertThat(app.execInContainer("id", "-u").getStdout().trim()).isEqualTo("65532");
                var response = java.net.http.HttpClient.newHttpClient()
                        .send(
                                java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://" + app.getHost() + ":"
                                                + app.getMappedPort(8080) + "/api/v1/profiles/me"))
                                        .GET()
                                        .build(),
                                java.net.http.HttpResponse.BodyHandlers.ofString());
                assertThat(response.statusCode()).isEqualTo(401);
                assertThat(app.getLogs()).contains("Started ProfileApplication");
            }
        }
    }
}
