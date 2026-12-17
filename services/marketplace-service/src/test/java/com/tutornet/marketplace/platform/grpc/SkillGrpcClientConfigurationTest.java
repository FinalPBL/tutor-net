package com.tutornet.marketplace.platform.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.marketplace.adapter.out.grpc.SkillValidationGrpcClient;
import com.tutornet.marketplace.application.port.out.ActiveSubjectGradeValidationPort;
import com.tutornet.marketplace.platform.configuration.SkillGrpcClientProperties;
import com.tutornet.marketplace.platform.web.error.ConfigurationException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.yaml.snakeyaml.Yaml;

class SkillGrpcClientConfigurationTest {
    private final SkillGrpcClientConfiguration configuration = new SkillGrpcClientConfiguration();

    @TempDir
    Path tempDirectory;

    @Test
    void awsDemoWorkloadLoadsTheSkillValidationPort() throws Exception {
        Map<?, ?> config = marketplaceConfigMap();
        String skillGrpcEnabled = String.valueOf(config.get("SKILL_GRPC_ENABLED"));
        assertThat(skillGrpcEnabled).isEqualTo("true");

        TestTlsMaterial tls = TestTlsMaterial.create(tempDirectory);
        new ApplicationContextRunner()
                .withUserConfiguration(SkillGrpcClientConfiguration.class)
                .withPropertyValues(
                        "spring.profiles.active=aws-demo",
                        "tutornet.grpc.skill.enabled=" + skillGrpcEnabled,
                        "tutornet.grpc.skill.target=" + config.get("SKILL_GRPC_TARGET"),
                        "tutornet.grpc.skill.certificate-chain=" + tls.certificate(),
                        "tutornet.grpc.skill.private-key=" + tls.privateKey(),
                        "tutornet.grpc.skill.trust-certificate-collection=" + tls.certificate(),
                        "tutornet.grpc.skill.client-identity=spiffe://tutornet/marketplace-service",
                        "tutornet.grpc.skill.deadline=2s",
                        "tutornet.grpc.skill.max-retries=2")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(ActiveSubjectGradeValidationPort.class);
                    assertThat(context.getBean(ActiveSubjectGradeValidationPort.class))
                            .isInstanceOf(SkillValidationGrpcClient.class);
                });
    }

    @Test
    void enabledClientRejectsPlaintextTargetBeforeOpeningAChannel() {
        var properties = new SkillGrpcClientProperties(
                true,
                "http://skill-service:9090",
                "",
                "client.crt",
                "client.key",
                "ca.crt",
                "spiffe://tutornet/marketplace-service",
                Duration.ofSeconds(2),
                2);

        assertThatThrownBy(() -> configuration.skillValidationClient(properties))
                .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void enabledClientRejectsMissingMutualTlsMaterial() {
        var properties = new SkillGrpcClientProperties(
                true,
                "skill-service:9090",
                "",
                "",
                "",
                "",
                "spiffe://tutornet/marketplace-service",
                Duration.ofSeconds(2),
                2);

        assertThatThrownBy(() -> configuration.skillValidationClient(properties))
                .isInstanceOf(ConfigurationException.class);
    }

    private static Map<?, ?> marketplaceConfigMap() throws Exception {
        Path directory = Path.of("").toAbsolutePath();
        Path workloads = null;
        while (directory != null) {
            Path candidate = directory.resolve("infrastructure/kubernetes/awsr-demo/apps/workloads.yaml");
            if (Files.isRegularFile(candidate)) {
                workloads = candidate;
                break;
            }
            directory = directory.getParent();
        }
        if (workloads == null) throw new IllegalStateException("awsr-demo workloads.yaml was not found");

        try (var reader = Files.newBufferedReader(workloads)) {
            for (Object document : new Yaml().loadAll(reader)) {
                if (document instanceof Map<?, ?> resource
                        && "ConfigMap".equals(resource.get("kind"))
                        && resource.get("metadata") instanceof Map<?, ?> metadata
                        && "marketplace-service-config".equals(metadata.get("name"))
                        && resource.get("data") instanceof Map<?, ?> data) {
                    return data;
                }
            }
        }
        throw new IllegalStateException("marketplace-service-config ConfigMap was not found");
    }

    private record TestTlsMaterial(Path certificate, Path privateKey) {
        private static TestTlsMaterial create(Path directory) throws Exception {
            Path storePath = directory.resolve("skill-client.p12");
            Path certificatePath = directory.resolve("skill-client.crt");
            Path privateKeyPath = directory.resolve("skill-client.key");
            String password = "test-only";
            Path keytool = Path.of(System.getProperty("java.home"), "bin", "keytool");
            Process process = new ProcessBuilder(
                            keytool.toString(),
                            "-genkeypair",
                            "-noprompt",
                            "-alias",
                            "marketplace",
                            "-keyalg",
                            "RSA",
                            "-keysize",
                            "2048",
                            "-validity",
                            "2",
                            "-dname",
                            "CN=marketplace-test",
                            "-storetype",
                            "PKCS12",
                            "-keystore",
                            storePath.toString(),
                            "-storepass",
                            password,
                            "-keypass",
                            password)
                    .redirectErrorStream(true)
                    .start();
            if (!process.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IllegalStateException("Timed out creating test TLS material");
            }
            String output = new String(process.getInputStream().readAllBytes());
            if (process.exitValue() != 0) {
                throw new IllegalStateException("Unable to create test TLS material: " + output);
            }

            KeyStore store = KeyStore.getInstance("PKCS12");
            try (InputStream input = Files.newInputStream(storePath)) {
                store.load(input, password.toCharArray());
            }
            var certificate = store.getCertificate("marketplace");
            var privateKey = store.getKey("marketplace", password.toCharArray());
            Files.writeString(certificatePath, pem("CERTIFICATE", certificate.getEncoded()));
            Files.writeString(privateKeyPath, pem("PRIVATE KEY", privateKey.getEncoded()));
            return new TestTlsMaterial(certificatePath, privateKeyPath);
        }

        private static String pem(String type, byte[] bytes) {
            return "-----BEGIN " + type + "-----\n"
                    + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(bytes)
                    + "\n-----END " + type + "-----\n";
        }
    }
}
