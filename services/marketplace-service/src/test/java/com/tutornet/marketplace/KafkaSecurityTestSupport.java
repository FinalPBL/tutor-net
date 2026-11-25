package com.tutornet.marketplace;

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
    static final String PUBLISHER = "marketplace-publisher";
    static final String OBSERVER = "marketplace-observer";
    static final String UNAUTHORIZED = "marketplace-unauthorized";
    static final String ADMIN_PASSWORD = "bootstrap-admin-password";
    static final String CONTROLLER_PASSWORD = "kraft-controller-password";
    static final String PUBLISHER_PASSWORD = "marketplace-publisher-password";
    static final String OBSERVER_PASSWORD = "marketplace-observer-password";
    static final String UNAUTHORIZED_PASSWORD = "marketplace-unauthorized-password";
    static final String STORE_PASSWORD = "changeit";
    static final String OBSERVER_GROUP_PREFIX = "marketplace-security-observer";

    private KafkaSecurityTestSupport() {}

    static TlsMaterial tlsMaterial() throws Exception {
        Path dir = Files.createTempDirectory("marketplace-kafka-security-");
        Path ca = dir.resolve("ca.p12"), caCert = dir.resolve("ca.crt"), server = dir.resolve("server.p12");
        Path csr = dir.resolve("server.csr"), signed = dir.resolve("server.crt"), trust = dir.resolve("trust.p12");
        Path wrong = dir.resolve("wrong-trust.p12"),
                key = dir.resolve("server-key.txt"),
                store = dir.resolve("server-keystore.txt");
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
                caCert);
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
        keytool("-certreq", "-alias", "broker", "-keystore", server, "-storepass", STORE_PASSWORD, "-file", csr);
        keytool(
                "-gencert",
                "-alias",
                "test-ca",
                "-keystore",
                ca,
                "-storepass",
                STORE_PASSWORD,
                "-infile",
                csr,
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
                caCert);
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
                caCert);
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
                wrong,
                "-storetype",
                "PKCS12",
                "-storepass",
                STORE_PASSWORD,
                "-keypass",
                STORE_PASSWORD);
        Files.writeString(key, STORE_PASSWORD);
        Files.writeString(store, STORE_PASSWORD);
        Path jaas = dir.resolve("kafka_server_jaas.conf");
        Files.writeString(
                jaas,
                "KafkaServer {\n org.apache.kafka.common.security.scram.ScramLoginModule required\n username=\"" + ADMIN
                        + "\" password=\"" + ADMIN_PASSWORD + "\";\n};\n");
        return new TlsMaterial(dir, server, trust, wrong, key, store, jaas);
    }

    static Map<String, Object> clientProperties(String bootstrap, String user, String password, Path trust) {
        Map<String, Object> p = new HashMap<>();
        p.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        p.put("security.protocol", SecurityProtocol.SASL_SSL.name());
        p.put("sasl.mechanism", "SCRAM-SHA-256");
        p.put("sasl.jaas.config", jaas(user, password));
        p.put("ssl.truststore.location", trust.toAbsolutePath().toString());
        p.put("ssl.truststore.password", STORE_PASSWORD);
        p.put("ssl.truststore.type", "PKCS12");
        p.put("ssl.endpoint.identification.algorithm", "HTTPS");
        return p;
    }

    static Map<String, Object> anonymousClientProperties(String bootstrap, Path truststore) {
        Map<String, Object> p = new HashMap<>();
        p.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        p.put("security.protocol", SecurityProtocol.SASL_SSL.name());
        p.put("sasl.mechanism", "SCRAM-SHA-256");
        p.put("sasl.jaas.config", jaas("anonymous", "anonymous-password"));
        p.put("ssl.truststore.location", truststore.toString());
        p.put("ssl.truststore.password", STORE_PASSWORD);
        p.put("ssl.truststore.type", "PKCS12");
        p.put("ssl.endpoint.identification.algorithm", "HTTPS");
        p.put("request.timeout.ms", "5000");
        p.put("retries", "0");
        return p;
    }

    static String jaas(String user, String password) {
        return "org.apache.kafka.common.security.scram.ScramLoginModule required username=\"" + user + "\" password=\""
                + password + "\";";
    }

    static void assertCause(Throwable failure, Class<? extends Throwable> expected) {
        for (Throwable t = failure; t != null; t = t.getCause()) if (expected.isInstance(t)) return;
        throw new AssertionError("Expected cause " + expected.getName(), failure);
    }

    static final class TlsMaterial implements AutoCloseable {
        final Path directory, serverKeystore, truststore, wrongTruststore, keyCredentials, keystoreCredentials, jaas;

        private TlsMaterial(Path d, Path s, Path t, Path w, Path k, Path c, Path j) {
            directory = d;
            serverKeystore = s;
            truststore = t;
            wrongTruststore = w;
            keyCredentials = k;
            keystoreCredentials = c;
            jaas = j;
        }

        public void close() throws IOException {
            try (var paths = Files.walk(directory)) {
                paths.sorted((a, b) -> b.compareTo(a)).forEach(p -> {
                    try {
                        Files.deleteIfExists(p);
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                });
            }
        }
    }

    static final class SecureKafkaContainer extends KafkaContainer {
        private final TlsMaterial tls;
        private final String topic;

        SecureKafkaContainer(TlsMaterial t, String topic) {
            super(DockerImageName.parse(IMAGE));
            tls = t;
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
            withCopyFileToContainer(MountableFile.forHostPath(t.serverKeystore), "/etc/kafka/secrets/server.p12");
            withCopyFileToContainer(
                    MountableFile.forHostPath(t.truststore), "/etc/kafka/secrets/client-truststore.p12");
            withCopyFileToContainer(MountableFile.forHostPath(t.keyCredentials), "/etc/kafka/secrets/server-key.txt");
            withCopyFileToContainer(
                    MountableFile.forHostPath(t.keystoreCredentials), "/etc/kafka/secrets/server-keystore.txt");
            withCopyFileToContainer(MountableFile.forHostPath(t.jaas), "/etc/kafka/secrets/kafka_server_jaas.conf");
            waitingFor(Wait.forLogMessage(".*Transitioning from RECOVERY to RUNNING.*", 1));
        }

        protected void containerIsStarting(InspectContainerResponse info) {
            String advertised = "CLIENT://localhost:" + getMappedPort(9092) + ",BROKER://localhost:9093";
            String c = "#!/usr/bin/env bash\nexport KAFKA_ADVERTISED_LISTENERS=" + advertised
                    + "\n. /etc/kafka/docker/bash-config\n. /etc/kafka/docker/configureDefaults\n. /etc/kafka/docker/configure\n/opt/kafka/bin/kafka-run-class.sh kafka.docker.KafkaDockerWrapper setup --default-configs-dir /etc/kafka/docker --mounted-configs-dir /mnt/shared/config --final-configs-dir /opt/kafka/config\nfind /tmp/kafka-logs -mindepth 1 -delete\n/opt/kafka/bin/kafka-storage.sh format --ignore-formatted -t \"$CLUSTER_ID\" -c /opt/kafka/config/server.properties --add-scram 'SCRAM-SHA-256=[name="
                    + ADMIN + ",password=" + ADMIN_PASSWORD + "]' --add-scram 'SCRAM-SHA-256=[name=" + CONTROLLER
                    + ",password=" + CONTROLLER_PASSWORD + "]' --add-scram 'SCRAM-SHA-256=[name=" + PUBLISHER
                    + ",password=" + PUBLISHER_PASSWORD + "]' --add-scram 'SCRAM-SHA-256=[name=" + OBSERVER
                    + ",password=" + OBSERVER_PASSWORD + "]' --add-scram 'SCRAM-SHA-256=[name=" + UNAUTHORIZED
                    + ",password=" + UNAUTHORIZED_PASSWORD
                    + "]'\nexec /opt/kafka/bin/kafka-server-start.sh /opt/kafka/config/server.properties\n";
            copyFileToContainer(Transferable.of(c, 0777), "/tmp/testcontainers_start.sh");
            info.getConfig().withCmd(new String[] {"/bin/bash", "-lc", "/tmp/testcontainers_start.sh"});
        }

        public void start() {
            super.start();
            String bootstrap = "localhost:" + getMappedPort(9092);
            try (Admin a = Admin.create(clientProperties(bootstrap, ADMIN, ADMIN_PASSWORD, tls.truststore))) {
                a.createTopics(List.of(new NewTopic(topic, 1, (short) 1))).all().get(30, TimeUnit.SECONDS);
                List<AclBinding> b = new ArrayList<>();
                b.add(allow(PUBLISHER, AclOperation.WRITE));
                b.add(allow(PUBLISHER, AclOperation.DESCRIBE));
                b.add(allow(OBSERVER, AclOperation.READ));
                b.add(allow(OBSERVER, AclOperation.DESCRIBE));
                b.add(allowGroup(OBSERVER, OBSERVER_GROUP_PREFIX));
                a.createAcls(b).all().get(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            } catch (ExecutionException | java.util.concurrent.TimeoutException e) {
                throw new AssertionError("Kafka ACL setup failed", e);
            }
        }

        private AclBinding allow(String p, AclOperation op) {
            return new AclBinding(
                    new ResourcePattern(ResourceType.TOPIC, topic, PatternType.LITERAL),
                    new AccessControlEntry("User:" + p, "*", op, AclPermissionType.ALLOW));
        }

        private AclBinding allowGroup(String p, String g) {
            return new AclBinding(
                    new ResourcePattern(ResourceType.GROUP, g, PatternType.PREFIXED),
                    new AccessControlEntry("User:" + p, "*", AclOperation.READ, AclPermissionType.ALLOW));
        }
    }

    private static void keytool(Object... args) throws Exception {
        List<String> c = new ArrayList<>();
        c.add(Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
        for (Object a : args) c.add(String.valueOf(a));
        Process p = new ProcessBuilder(c).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        if (!p.waitFor(30, TimeUnit.SECONDS) || p.exitValue() != 0)
            throw new IllegalStateException("keytool failed: " + out);
    }
}
