package com.tutornet.profile.adapter.out.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.contracts.identity.v1.GetAccessContextRequest;
import com.tutornet.contracts.identity.v1.GetAccessContextResponse;
import com.tutornet.contracts.identity.v1.IdentityAccessServiceGrpc;
import com.tutornet.profile.application.error.ApiException;
import io.grpc.Attributes;
import io.grpc.Grpc;
import io.grpc.Server;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.netty.shaded.io.netty.handler.ssl.ClientAuth;
import io.grpc.stub.StreamObserver;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GrpcIdentityClientTlsIT {
    private static final String PASSWORD = "changeit";
    private static final String ALLOWED = "spiffe://tutornet/profile-service";
    private final UUID userId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
    private Path directory;
    private Material material;
    private Server server;

    @BeforeEach
    void start() throws Exception {
        directory = Files.createTempDirectory("profile-grpc-it-");
        material = Material.create(directory);
        server = server(false).start();
    }

    @AfterEach
    void stop() throws Exception {
        if (server != null) server.shutdownNow().awaitTermination(2, TimeUnit.SECONDS);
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
    void authorizedProfileSanGetsCanonicalContextOverMutualTls() throws Exception {
        var handle = client(material.profileClient, Duration.ofSeconds(2));
        try {
            var context = handle.client.fetch(userId);
            assertThat(context.userId()).isEqualTo(userId);
            assertThat(context.roles()).containsExactlyInAnyOrder("LEARNER", "TUTOR");
            assertThat(context.accountEnabled()).isTrue();
            assertThat(context.version()).isEqualTo(7L);
        } finally {
            handle.channel.shutdownNow();
        }
    }

    @Test
    void wrongSanIsDeniedAndFailsClosed() throws Exception {
        var handle = client(material.otherClient, Duration.ofSeconds(2));
        try {
            assertThatThrownBy(() -> handle.client.fetch(userId))
                    .isInstanceOf(ApiException.class)
                    .extracting("status")
                    .isEqualTo(503);
        } finally {
            handle.channel.shutdownNow();
        }
    }

    @Test
    void unavailableServerFailsClosed() throws Exception {
        var handle = client(material.profileClient, Duration.ofSeconds(2));
        server.shutdownNow().awaitTermination(2, TimeUnit.SECONDS);
        server = null;
        try {
            assertThatThrownBy(() -> handle.client.fetch(userId))
                    .isInstanceOf(ApiException.class)
                    .extracting("status")
                    .isEqualTo(503);
        } finally {
            handle.channel.shutdownNow();
        }
    }

    @Test
    void deadlineFailsClosed() throws Exception {
        server.shutdownNow().awaitTermination(2, TimeUnit.SECONDS);
        server = server(true).start();
        var handle = client(material.profileClient, Duration.ofMillis(50));
        try {
            assertThatThrownBy(() -> handle.client.fetch(userId))
                    .isInstanceOf(ApiException.class)
                    .extracting("status")
                    .isEqualTo(503);
        } finally {
            handle.channel.shutdownNow();
        }
    }

    private ClientHandle client(Path clientStore, Duration deadline) throws Exception {
        var channel = NettyChannelBuilder.forAddress("127.0.0.1", server.getPort())
                .overrideAuthority("localhost")
                .sslContext(GrpcSslContexts.forClient()
                        .trustManager(material.caCert.toFile())
                        .keyManager(keyManagers(clientStore))
                        .build())
                .build();
        return new ClientHandle(
                new GrpcIdentityClient(IdentityAccessServiceGrpc.newBlockingStub(channel), deadline), channel);
    }

    private record ClientHandle(GrpcIdentityClient client, io.grpc.ManagedChannel channel) {}

    private Server server(boolean delayed) throws Exception {
        var service = new IdentityAccessServiceGrpc.IdentityAccessServiceImplBase() {
            @Override
            public void getAccessContext(
                    GetAccessContextRequest request, StreamObserver<GetAccessContextResponse> observer) {
                if (delayed)
                    try {
                        Thread.sleep(500);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                observer.onNext(GetAccessContextResponse.newBuilder()
                        .setUserId(request.getUserId())
                        .addAllRoles(List.of("LEARNER", "TUTOR"))
                        .setAccountEnabled(true)
                        .setVersion(7)
                        .build());
                observer.onCompleted();
            }
        };
        return NettyServerBuilder.forPort(0)
                .sslContext(GrpcSslContexts.forServer(material.serverCert.toFile(), material.serverKey.toFile())
                        .trustManager(material.caCert.toFile())
                        .clientAuth(ClientAuth.REQUIRE)
                        .build())
                .addService(ServerInterceptors.intercept(service, new AuthorizationInterceptor()))
                .build();
    }

    private static final class AuthorizationInterceptor implements ServerInterceptor {
        @Override
        public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
                ServerCall<ReqT, RespT> call, io.grpc.Metadata headers, ServerCallHandler<ReqT, RespT> next) {
            if (!ALLOWED.equals(certificateIdentity(call.getAttributes()))) {
                call.close(Status.PERMISSION_DENIED, new io.grpc.Metadata());
                return new ServerCall.Listener<>() {};
            }
            return next.startCall(call, headers);
        }

        private static String certificateIdentity(Attributes attributes) {
            SSLSession session = attributes.get(Grpc.TRANSPORT_ATTR_SSL_SESSION);
            if (session == null) return null;
            try {
                var certificate = (X509Certificate) session.getPeerCertificates()[0];
                return (certificate.getSubjectAlternativeNames() == null
                                ? List.<List<?>>of()
                                : certificate.getSubjectAlternativeNames())
                        .stream()
                                .filter(entry ->
                                        entry.size() > 1 && Integer.valueOf(6).equals(entry.get(0)))
                                .map(entry -> String.valueOf(entry.get(1)))
                                .findFirst()
                                .orElse(null);
            } catch (Exception ex) {
                return null;
            }
        }
    }

    private record Material(Path caCert, Path serverCert, Path serverKey, Path profileClient, Path otherClient) {
        static Material create(Path dir) throws Exception {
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
                    "CN=Test CA",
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
            return new Material(
                    caCert,
                    serverCert,
                    serverKey,
                    leaf(dir, caStore, caCert, "profile", "CN=Profile", "SAN=uri:" + ALLOWED, "clientAuth"),
                    leaf(
                            dir,
                            caStore,
                            caCert,
                            "other",
                            "CN=Other",
                            "SAN=uri:spiffe://tutornet/other-service",
                            "clientAuth"));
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
    }

    private static javax.net.ssl.KeyManagerFactory keyManagers(Path keyStore) throws Exception {
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream input = Files.newInputStream(keyStore)) {
            store.load(input, PASSWORD.toCharArray());
        }
        var factory =
                javax.net.ssl.KeyManagerFactory.getInstance(javax.net.ssl.KeyManagerFactory.getDefaultAlgorithm());
        factory.init(store, PASSWORD.toCharArray());
        return factory;
    }

    private static void writePem(Path storePath, String alias, Path cert, Path key) throws Exception {
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream input = Files.newInputStream(storePath)) {
            store.load(input, PASSWORD.toCharArray());
        }
        var certificate = (X509Certificate) store.getCertificate(alias);
        var privateKey = (PrivateKey) store.getKey(alias, PASSWORD.toCharArray());
        Files.writeString(cert, pem("CERTIFICATE", certificate.getEncoded()), StandardCharsets.US_ASCII);
        Files.writeString(key, pem("PRIVATE KEY", privateKey.getEncoded()), StandardCharsets.US_ASCII);
    }

    private static String pem(String type, byte[] value) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(value) + "\n-----END " + type + "-----\n";
    }

    private static void keytool(Object... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
        for (Object arg : args) command.add(String.valueOf(arg));
        var process = new ProcessBuilder(command).redirectErrorStream(true).start();
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0) throw new IllegalStateException(output);
    }
}
