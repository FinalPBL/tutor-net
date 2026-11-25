package com.tutornet.skill;

import com.github.dockerjava.api.command.InspectContainerResponse;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.acl.AccessControlEntry;
import org.apache.kafka.common.acl.AclBinding;
import org.apache.kafka.common.acl.AclOperation;
import org.apache.kafka.common.acl.AclPermissionType;
import org.apache.kafka.common.resource.PatternType;
import org.apache.kafka.common.resource.ResourcePattern;
import org.apache.kafka.common.resource.ResourceType;
import org.apache.kafka.common.security.auth.SecurityProtocol;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

final class KafkaSecurityTestSupport {
    static final String IMAGE = "apache/kafka:3.9.1";
    static final String ADMIN = "bootstrap-admin";
    static final String CONTROLLER = "kraft-controller";
    static final String PUBLISHER = "skill-publisher";
    static final String OBSERVER = "skill-observer";
    static final String UNAUTHORIZED = "skill-unauthorized";
    static final String ADMIN_PASSWORD = "bootstrap-admin-password";
    static final String CONTROLLER_PASSWORD = "kraft-controller-password";
    static final String PUBLISHER_PASSWORD = "skill-publisher-password";
    static final String OBSERVER_PASSWORD = "skill-observer-password";
    static final String UNAUTHORIZED_PASSWORD = "skill-unauthorized-password";
    static final String STORE_PASSWORD = "changeit";
    static final String OBSERVER_GROUP_PREFIX = "skill-security-observer";

    private KafkaSecurityTestSupport() {}

    static TlsMaterial tlsMaterial() throws Exception {
        Path directory = Files.createTempDirectory("skill-kafka-security-");
        Path ca = directory.resolve("ca.p12");
        Path caCertificate = directory.resolve("ca.crt");
        Path server = directory.resolve("server.p12");
        Path request = directory.resolve("server.csr");
        Path signed = directory.resolve("server.crt");
        Path trust = directory.resolve("trust.p12");
        Path wrongTrust = directory.resolve("wrong-trust.p12");
        Path keyCredentials = directory.resolve("server-key.txt");
        Path keystoreCredentials = directory.resolve("server-keystore.txt");

        keytool(
                "-genkeypair",
                "-alias",
                "test-ca",
                "-keyalg",
                "RSA",
                "-keysize",
                "2048",
                "-validity",
                "1",
                "-dname",
                "CN=TutorNET Test CA",
                "-ext",
                "bc=ca:true",
                "-keystore",
                ca,
                "-storetype",
                "PKCS12",
                "-storepass",
                STORE_PASSWORD,
                "-keypass",
                STORE_PASSWORD);
        keytool(
                "-exportcert",
                "-alias",
                "test-ca",
                "-keystore",
                ca,
                "-storepass",
                STORE_PASSWORD,
                "-rfc",
                "-file",
                caCertificate);
        keytool(
                "-genkeypair",
                "-alias",
                "broker",
                "-keyalg",
                "RSA",
                "-keysize",
                "2048",
                "-validity",
                "1",
                "-dname",
                "CN=localhost",
                "-ext",
                "SAN=dns:localhost",
                "-keystore",
                server,
                "-storetype",
                "PKCS12",
                "-storepass",
                STORE_PASSWORD,
                "-keypass",
                STORE_PASSWORD);
        keytool("-certreq", "-alias", "broker", "-keystore", server, "-storepass", STORE_PASSWORD, "-file", request);
        keytool(
                "-gencert",
                "-alias",
                "test-ca",
                "-keystore",
                ca,
                "-storepass",
                STORE_PASSWORD,
                "-infile",
                request,
                "-outfile",
                signed,
                "-rfc",
                "-validity",
                "1",
                "-ext",
                "SAN=dns:localhost",
                "-ext",
                "KU=digitalSignature,keyEncipherment",
                "-ext",
                "EKU=serverAuth");
        keytool(
                "-importcert",
                "-alias",
                "test-ca",
                "-keystore",
                server,
                "-storepass",
                STORE_PASSWORD,
                "-noprompt",
                "-file",
                caCertificate);
        keytool(
                "-importcert",
                "-alias",
                "broker",
                "-keystore",
                server,
                "-storepass",
                STORE_PASSWORD,
                "-noprompt",
                "-file",
                signed);
        keytool(
                "-importcert",
                "-alias",
                "test-ca",
                "-keystore",
                trust,
                "-storetype",
                "PKCS12",
                "-storepass",
                STORE_PASSWORD,
                "-noprompt",
                "-file",
                caCertificate);
        keytool(
                "-genkeypair",
                "-alias",
                "wrong-ca",
                "-keyalg",
                "RSA",
                "-keysize",
                "2048",
                "-validity",
                "1",
                "-dname",
                "CN=Wrong Test CA",
                "-keystore",
                wrongTrust,
                "-storetype",
                "PKCS12",
                "-storepass",
                STORE_PASSWORD,
                "-keypass",
                STORE_PASSWORD);

        Path jaas = directory.resolve("kafka_server_jaas.conf");
        Files.writeString(keyCredentials, STORE_PASSWORD);
        Files.writeString(keystoreCredentials, STORE_PASSWORD);
        Files.writeString(
                jaas,
                "KafkaServer {\n"
                        + " org.apache.kafka.common.security.scram.ScramLoginModule required\n"
                        + " username=\"" + ADMIN + "\" password=\"" + ADMIN_PASSWORD + "\";\n"
                        + "};\n");
        return new TlsMaterial(directory, server, trust, wrongTrust, keyCredentials, keystoreCredentials, jaas);
    }

    static Map<String, Object> clientProperties(String bootstrap, String user, String password, Path truststore) {
        Map<String, Object> properties = new HashMap<>();
        properties.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        properties.put("security.protocol", SecurityProtocol.SASL_SSL.name());
        properties.put("sasl.mechanism", "SCRAM-SHA-256");
        properties.put("sasl.jaas.config", jaas(user, password));
        properties.put("ssl.truststore.location", truststore.toAbsolutePath().toString());
        properties.put("ssl.truststore.password", STORE_PASSWORD);
        properties.put("ssl.truststore.type", "PKCS12");
        properties.put("ssl.endpoint.identification.algorithm", "HTTPS");
        return properties;
    }

    static Map<String, Object> anonymousClientProperties(String bootstrap, Path truststore) {
        Map<String, Object> properties = new HashMap<>();
        properties.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        properties.put("security.protocol", SecurityProtocol.SASL_SSL.name());
        properties.put("sasl.mechanism", "SCRAM-SHA-256");
        properties.put("sasl.jaas.config", jaas("anonymous", "anonymous-password"));
        properties.put("ssl.truststore.location", truststore.toString());
        properties.put("ssl.truststore.password", STORE_PASSWORD);
        properties.put("ssl.truststore.type", "PKCS12");
        properties.put("ssl.endpoint.identification.algorithm", "HTTPS");
        properties.put("request.timeout.ms", "5000");
        properties.put("retries", "0");
        return properties;
    }

    static String jaas(String user, String password) {
        return "org.apache.kafka.common.security.scram.ScramLoginModule required username=\"" + user + "\" password=\""
                + password + "\";";
    }

    static void assertCause(Throwable failure, Class<? extends Throwable> expected) {
        Throwable current = failure;
        while (current != null) {
            if (expected.isInstance(current)) return;
            current = current.getCause();
        }
        throw new AssertionError("Expected cause " + expected.getName(), failure);
    }

    static final class TlsMaterial implements AutoCloseable {
        final Path directory;
        final Path serverKeystore;
        final Path truststore;
        final Path wrongTruststore;
        final Path keyCredentials;
        final Path keystoreCredentials;
        final Path jaas;

        private TlsMaterial(
                Path directory,
                Path serverKeystore,
                Path truststore,
                Path wrongTruststore,
                Path keyCredentials,
                Path keystoreCredentials,
                Path jaas) {
            this.directory = directory;
            this.serverKeystore = serverKeystore;
            this.truststore = truststore;
            this.wrongTruststore = wrongTruststore;
            this.keyCredentials = keyCredentials;
            this.keystoreCredentials = keystoreCredentials;
            this.jaas = jaas;
        }

        @Override
        public void close() throws IOException {
            try (var paths = Files.walk(directory)) {
                paths.sorted((left, right) -> right.compareTo(left)).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException exception) {
                        throw new RuntimeException(exception);
                    }
                });
            }
        }
    }

    static final class SecureKafkaContainer extends KafkaContainer {
        private final TlsMaterial tls;
        private final String topic;

        SecureKafkaContainer(TlsMaterial tls, String topic) {
            super(DockerImageName.parse(IMAGE));
            this.tls = tls;
            this.topic = topic;
            withEnv("KAFKA_LISTENERS", "CLIENT://0.0.0.0:9092,BROKER://0.0.0.0:9093,CONTROLLER://0.0.0.0:9094");
            withEnv("KAFKA_LISTENER_SECURITY_PROTOCOL_MAP", "CLIENT:SASL_SSL,BROKER:SASL_SSL,CONTROLLER:SASL_SSL");
            withEnv("KAFKA_PROCESS_ROLES", "broker,controller");
            withEnv("KAFKA_NODE_ID", "1");
            withEnv("KAFKA_INTER_BROKER_LISTENER_NAME", "BROKER");
            withEnv("KAFKA_CONTROLLER_LISTENER_NAMES", "CONTROLLER");
            withEnv("KAFKA_CONTROLLER_QUORUM_VOTERS", "1@localhost:9094");
            withEnv("KAFKA_SASL_ENABLED_MECHANISMS", "SCRAM-SHA-256");
            withEnv("KAFKA_SASL_MECHANISM_INTER_BROKER_PROTOCOL", "SCRAM-SHA-256");
            withEnv("KAFKA_SASL_MECHANISM_CONTROLLER_PROTOCOL", "SCRAM-SHA-256");
            withEnv(
                    "KAFKA_LISTENER_NAME_CONTROLLER_SCRAM___SHA___256_SASL_JAAS_CONFIG",
                    jaas(CONTROLLER, CONTROLLER_PASSWORD));
            withEnv("KAFKA_AUTHORIZER_CLASS_NAME", "org.apache.kafka.metadata.authorizer.StandardAuthorizer");
            withEnv("KAFKA_ALLOW_EVERYONE_IF_NO_ACL_FOUND", "false");
            withEnv("KAFKA_SUPER_USERS", "User:" + ADMIN + ";User:" + CONTROLLER);
            withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false");
            withEnv("KAFKA_SSL_KEYSTORE_FILENAME", "server.p12");
            withEnv("KAFKA_SSL_KEY_CREDENTIALS", "server-key.txt");
            withEnv("KAFKA_SSL_KEYSTORE_CREDENTIALS", "server-keystore.txt");
            withEnv("KAFKA_SSL_KEYSTORE_TYPE", "PKCS12");
            withEnv("KAFKA_SSL_KEYSTORE_LOCATION", "/etc/kafka/secrets/server.p12");
            withEnv("KAFKA_SSL_KEY_PASSWORD", STORE_PASSWORD);
            withEnv("KAFKA_SSL_KEYSTORE_PASSWORD", STORE_PASSWORD);
            withEnv("KAFKA_SSL_TRUSTSTORE_FILENAME", "client-truststore.p12");
            withEnv("KAFKA_SSL_TRUSTSTORE_TYPE", "PKCS12");
            withEnv("KAFKA_SSL_TRUSTSTORE_LOCATION", "/etc/kafka/secrets/client-truststore.p12");
            withEnv("KAFKA_SSL_TRUSTSTORE_PASSWORD", STORE_PASSWORD);
            withEnv("KAFKA_SSL_CLIENT_AUTH", "none");
            withEnv("KAFKA_OPTS", "-Djava.security.auth.login.config=/etc/kafka/secrets/kafka_server_jaas.conf");
            withCopyFileToContainer(MountableFile.forHostPath(tls.serverKeystore), "/etc/kafka/secrets/server.p12");
            withCopyFileToContainer(
                    MountableFile.forHostPath(tls.truststore), "/etc/kafka/secrets/client-truststore.p12");
            withCopyFileToContainer(MountableFile.forHostPath(tls.keyCredentials), "/etc/kafka/secrets/server-key.txt");
            withCopyFileToContainer(
                    MountableFile.forHostPath(tls.keystoreCredentials), "/etc/kafka/secrets/server-keystore.txt");
            withCopyFileToContainer(MountableFile.forHostPath(tls.jaas), "/etc/kafka/secrets/kafka_server_jaas.conf");
            waitingFor(Wait.forLogMessage(".*Transitioning from RECOVERY to RUNNING.*", 1));
        }

        @Override
        protected void containerIsStarting(InspectContainerResponse containerInfo) {
            String advertised = "CLIENT://localhost:" + getMappedPort(9092) + ",BROKER://localhost:9093";
            String command = "#!/usr/bin/env bash\n"
                    + "export KAFKA_ADVERTISED_LISTENERS=" + advertised + "\n"
                    + ". /etc/kafka/docker/bash-config\n"
                    + ". /etc/kafka/docker/configureDefaults\n"
                    + ". /etc/kafka/docker/configure\n"
                    + "/opt/kafka/bin/kafka-run-class.sh kafka.docker.KafkaDockerWrapper setup "
                    + "--default-configs-dir /etc/kafka/docker --mounted-configs-dir /mnt/shared/config "
                    + "--final-configs-dir /opt/kafka/config\n"
                    + "find /tmp/kafka-logs -mindepth 1 -delete\n"
                    + "/opt/kafka/bin/kafka-storage.sh format --ignore-formatted -t \"$CLUSTER_ID\" "
                    + "-c /opt/kafka/config/server.properties "
                    + "--add-scram 'SCRAM-SHA-256=[name=" + ADMIN + ",password=" + ADMIN_PASSWORD + "]' "
                    + "--add-scram 'SCRAM-SHA-256=[name=" + CONTROLLER + ",password=" + CONTROLLER_PASSWORD + "]' "
                    + "--add-scram 'SCRAM-SHA-256=[name=" + PUBLISHER + ",password=" + PUBLISHER_PASSWORD + "]' "
                    + "--add-scram 'SCRAM-SHA-256=[name=" + OBSERVER + ",password=" + OBSERVER_PASSWORD + "]' "
                    + "--add-scram 'SCRAM-SHA-256=[name=" + UNAUTHORIZED + ",password=" + UNAUTHORIZED_PASSWORD + "]'\n"
                    + "exec /opt/kafka/bin/kafka-server-start.sh /opt/kafka/config/server.properties\n";
            copyFileToContainer(Transferable.of(command, 0777), "/tmp/testcontainers_start.sh");
            containerInfo.getConfig().withCmd(new String[] {"/bin/bash", "-lc", "/tmp/testcontainers_start.sh"});
        }

        @Override
        public void start() {
            super.start();
            configureAcls();
        }

        private void configureAcls() {
            String bootstrap = "localhost:" + getMappedPort(9092);
            try (Admin admin = Admin.create(clientProperties(bootstrap, ADMIN, ADMIN_PASSWORD, tls.truststore))) {
                admin.createTopics(List.of(new NewTopic(topic, 1, (short) 1)))
                        .all()
                        .get(30, TimeUnit.SECONDS);
                List<AclBinding> bindings = new ArrayList<>();
                bindings.add(allow(PUBLISHER, AclOperation.WRITE));
                bindings.add(allow(PUBLISHER, AclOperation.DESCRIBE));
                bindings.add(allow(OBSERVER, AclOperation.READ));
                bindings.add(allow(OBSERVER, AclOperation.DESCRIBE));
                bindings.add(allowGroup(OBSERVER, OBSERVER_GROUP_PREFIX));
                admin.createAcls(bindings).all().get(30, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Kafka ACL setup interrupted", exception);
            } catch (ExecutionException | java.util.concurrent.TimeoutException exception) {
                throw new AssertionError("Kafka ACL setup failed", exception);
            }
        }

        private AclBinding allow(String principal, AclOperation operation) {
            return new AclBinding(
                    new ResourcePattern(ResourceType.TOPIC, topic, PatternType.LITERAL),
                    new AccessControlEntry("User:" + principal, "*", operation, AclPermissionType.ALLOW));
        }

        private AclBinding allowGroup(String principal, String group) {
            return new AclBinding(
                    new ResourcePattern(ResourceType.GROUP, group, PatternType.PREFIXED),
                    new AccessControlEntry("User:" + principal, "*", AclOperation.READ, AclPermissionType.ALLOW));
        }
    }

    private static void keytool(Object... arguments) throws Exception {
        String executable =
                Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
        List<String> command = new ArrayList<>();
        command.add(executable);
        for (Object argument : arguments) command.add(String.valueOf(argument));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0) {
            throw new IllegalStateException("keytool failed: " + output);
        }
    }
}
