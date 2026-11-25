package com.tutornet.identity.adapter.in.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.tutornet.contracts.identity.v1.GetAccessContextRequest;
import com.tutornet.contracts.identity.v1.IdentityAccessServiceGrpc;
import com.tutornet.identity.application.port.in.AccountOperations;
import com.tutornet.identity.platform.grpc.GrpcServerConfiguration;
import com.tutornet.identity.platform.grpc.GrpcServerMetrics;
import com.tutornet.identity.platform.grpc.GrpcServerProperties;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.netty.shaded.io.netty.handler.ssl.ClientAuth;
import io.grpc.netty.shaded.io.netty.handler.ssl.SslContext;
import io.grpc.netty.shaded.io.netty.handler.ssl.SslContextBuilder;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManagerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class IdentityAccessGrpcIT {
    private static final String PASSWORD = "changeit";
    private static final String ALLOWED = "spiffe://tutornet/profile-service";
    private final AccountOperations accounts = mock(AccountOperations.class);
    private final UUID userId = UUID.randomUUID();
    private Path directory;
    private Material material;
    private Server server;

    @BeforeEach
    void start() throws Exception {
        directory = Files.createTempDirectory("identity-grpc-it-");
        material = Material.create(directory);
        when(accounts.accessContext(userId))
                .thenReturn(new AccountOperations.AccessContext(userId, List.of("LEARNER"), true, 3));
        var properties = new GrpcServerProperties(true, 0, "", "", "", ALLOWED, java.time.Duration.ofSeconds(2));
        var service = new IdentityAccessGrpcService(accounts);
        server = NettyServerBuilder.forPort(0)
                .sslContext(material.serverContext())
                .addService(ServerInterceptors.intercept(
                        service,
                        new GrpcServerConfiguration.AuthorizationInterceptor(
                                properties, new GrpcServerMetrics(new SimpleMeterRegistry()))))
                .build()
                .start();
    }

    @AfterEach
    void stop() throws Exception {
        if (server != null) server.shutdown().awaitTermination(2, TimeUnit.SECONDS);
        if (directory != null)
            try (var paths = Files.walk(directory)) {
                paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (Exception ignored) {
                    }
                });
            }
    }

    @Test
    void trustedProfileClientGetsAuthoritativeContextOverMtls() throws Exception {
        ManagedChannel channel = material.channel(server.getPort(), material.profileClient);
        try {
            var response = IdentityAccessServiceGrpc.newBlockingStub(channel)
                    .getAccessContext(GetAccessContextRequest.newBuilder()
                            .setUserId(userId.toString())
                            .build());
            assertThat(response.getUserId()).isEqualTo(userId.toString());
            assertThat(response.getRolesList()).containsExactly("LEARNER");
            assertThat(response.getVersion()).isEqualTo(3);
        } finally {
            channel.shutdownNow();
        }
    }

    @Test
    void wrongSanIsDeniedAfterTrustedTlsAndPlaintextIsRejected() throws Exception {
        ManagedChannel denied = material.channel(server.getPort(), material.otherClient);
        try {
            assertThatThrownBy(() -> IdentityAccessServiceGrpc.newBlockingStub(denied)
                            .getAccessContext(GetAccessContextRequest.newBuilder()
                                    .setUserId(userId.toString())
                                    .build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .extracting(ex -> ((StatusRuntimeException) ex).getStatus().getCode())
                    .isEqualTo(Status.Code.PERMISSION_DENIED);
        } finally {
            denied.shutdownNow();
        }

        ManagedChannel plaintext = ManagedChannelBuilder.forAddress("127.0.0.1", server.getPort())
                .usePlaintext()
                .build();
        try {
            assertThatThrownBy(() -> IdentityAccessServiceGrpc.newBlockingStub(plaintext)
                            .getAccessContext(GetAccessContextRequest.newBuilder()
                                    .setUserId(userId.toString())
                                    .build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .extracting(ex -> ((StatusRuntimeException) ex).getStatus().getCode())
                    .isEqualTo(Status.Code.UNAVAILABLE);
        } finally {
            plaintext.shutdownNow();
        }
    }

    @Test
    void clientWithoutCertificateCannotHandshake() throws Exception {
        ManagedChannel channel = NettyChannelBuilder.forAddress("127.0.0.1", server.getPort())
                .overrideAuthority("localhost")
                .sslContext(GrpcSslContexts.forClient()
                        .trustManager(material.ca().toFile())
                        .build())
                .build();
        try {
            assertThatThrownBy(() -> IdentityAccessServiceGrpc.newBlockingStub(channel)
                            .getAccessContext(GetAccessContextRequest.newBuilder()
                                    .setUserId(userId.toString())
                                    .build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .extracting(ex -> ((StatusRuntimeException) ex).getStatus().getCode())
                    .isEqualTo(Status.Code.UNAVAILABLE);
        } finally {
            channel.shutdownNow();
        }
    }

    public static record Material(Path ca, Path serverCert, Path serverKey, Path profileClient, Path otherClient) {
        public static Material create(Path dir) throws Exception {
            Path caStore = dir.resolve("ca.p12"), caCert = dir.resolve("ca.crt");
            keytool(
                    "-genkeypair",
                    "-alias",
                    "ca",
                    "-keyalg",
                    "RSA",
                    "-keysize",
                    "2048",
                    "-validity",
                    "2",
                    "-dname",
                    "CN=Identity Test CA",
                    "-ext",
                    "bc=ca:true",
                    "-keystore",
                    caStore,
                    "-storetype",
                    "PKCS12",
                    "-storepass",
                    PASSWORD,
                    "-keypass",
                    PASSWORD);
            keytool(
                    "-exportcert",
                    "-alias",
                    "ca",
                    "-keystore",
                    caStore,
                    "-storepass",
                    PASSWORD,
                    "-rfc",
                    "-file",
                    caCert);
            Path serverStore = leaf(dir, caStore, caCert, "server", "CN=localhost", "SAN=dns:localhost", "serverAuth");
            Path serverCert = dir.resolve("server.pem"), serverKey = dir.resolve("server-key.pem");
            writePem(serverStore, "server", serverCert, serverKey);
            Path profile = leaf(dir, caStore, caCert, "profile", "CN=Profile", "SAN=uri:" + ALLOWED, "clientAuth");
            Path other = leaf(
                    dir, caStore, caCert, "other", "CN=Other", "SAN=uri:spiffe://tutornet/other-service", "clientAuth");
            return new Material(caCert, serverCert, serverKey, profile, other);
        }

        public SslContext serverContext() throws Exception {
            return GrpcSslContexts.configure(SslContextBuilder.forServer(serverCert.toFile(), serverKey.toFile()))
                    .trustManager(ca.toFile())
                    .clientAuth(ClientAuth.REQUIRE)
                    .protocols("TLSv1.3", "TLSv1.2")
                    .build();
        }

        public ManagedChannel channel(int port, Path client) throws Exception {
            return NettyChannelBuilder.forAddress("127.0.0.1", port)
                    .overrideAuthority("localhost")
                    .sslContext(GrpcSslContexts.forClient()
                            .trustManager(ca.toFile())
                            .keyManager(keyManagers(client))
                            .build())
                    .build();
        }

        private static Path leaf(Path dir, Path caStore, Path caCert, String alias, String dn, String san, String eku)
                throws Exception {
            Path store = dir.resolve(alias + ".p12"),
                    csr = dir.resolve(alias + ".csr"),
                    signed = dir.resolve(alias + ".crt");
            keytool(
                    "-genkeypair",
                    "-alias",
                    alias,
                    "-keyalg",
                    "RSA",
                    "-keysize",
                    "2048",
                    "-validity",
                    "2",
                    "-dname",
                    dn,
                    "-ext",
                    san,
                    "-keystore",
                    store,
                    "-storetype",
                    "PKCS12",
                    "-storepass",
                    PASSWORD,
                    "-keypass",
                    PASSWORD);
            keytool("-certreq", "-alias", alias, "-keystore", store, "-storepass", PASSWORD, "-file", csr);
            keytool(
                    "-gencert",
                    "-alias",
                    "ca",
                    "-keystore",
                    caStore,
                    "-storepass",
                    PASSWORD,
                    "-infile",
                    csr,
                    "-outfile",
                    signed,
                    "-rfc",
                    "-validity",
                    "2",
                    "-ext",
                    san,
                    "-ext",
                    "EKU=" + eku);
            keytool(
                    "-importcert",
                    "-alias",
                    "ca",
                    "-keystore",
                    store,
                    "-storepass",
                    PASSWORD,
                    "-noprompt",
                    "-file",
                    caCert);
            keytool(
                    "-importcert",
                    "-alias",
                    alias,
                    "-keystore",
                    store,
                    "-storepass",
                    PASSWORD,
                    "-noprompt",
                    "-file",
                    signed);
            return store;
        }

        private static KeyManagerFactory keyManagers(Path keyStore) throws Exception {
            KeyStore store = KeyStore.getInstance("PKCS12");
            try (InputStream input = Files.newInputStream(keyStore)) {
                store.load(input, PASSWORD.toCharArray());
            }
            KeyManagerFactory factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            factory.init(store, PASSWORD.toCharArray());
            return factory;
        }

        private static void writePem(Path storePath, String alias, Path cert, Path key) throws Exception {
            KeyStore store = KeyStore.getInstance("PKCS12");
            try (InputStream input = Files.newInputStream(storePath)) {
                store.load(input, PASSWORD.toCharArray());
            }
            X509Certificate certificate = (X509Certificate) store.getCertificate(alias);
            PrivateKey privateKey = (PrivateKey) store.getKey(alias, PASSWORD.toCharArray());
            Files.writeString(cert, pem("CERTIFICATE", certificate.getEncoded()), StandardCharsets.US_ASCII);
            Files.writeString(key, pem("PRIVATE KEY", privateKey.getEncoded()), StandardCharsets.US_ASCII);
        }

        private static String pem(String type, byte[] value) {
            return "-----BEGIN " + type + "-----\n"
                    + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(value) + "\n-----END " + type
                    + "-----\n";
        }

        private static void keytool(Object... args) throws Exception {
            var command = new java.util.ArrayList<String>();
            command.add(
                    Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
            for (Object arg : args) command.add(String.valueOf(arg));
            var process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new IllegalStateException(output);
        }
    }
}
