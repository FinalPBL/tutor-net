package com.tutornet.profile.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ProfileIdentitySpringE2EITConfigurationTest {
    private static final Path configuredJar = createConfiguredJar();

    static {
        System.setProperty("c05.identity.jar", configuredJar.toString());
    }

    private static Path createConfiguredJar() {
        try {
            return Files.createTempFile("identity-service-configured", ".jar");
        } catch (Exception ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    @Test
    void resolvesExplicitIdentityJarProperty() throws Exception {
        Path jar = Files.createTempFile("identity-service", ".jar");

        assertThat(ProfileIdentitySpringE2EIT.resolveIdentityJar(jar.toString(), Path.of("ignored")))
                .isEqualTo(jar.toAbsolutePath().normalize());
    }

    @Test
    void resolvesRepositoryRelativeIdentityJarWithoutLocalDriveFallback() throws Exception {
        Path root = Files.createTempDirectory("profile-repository");
        Path profileModule = root.resolve("services/profile-service");
        Files.createDirectories(profileModule);
        Path jar = root.resolve("services/identity-service/target/identity-service-0.1.0-SNAPSHOT.jar");
        Files.createDirectories(jar.getParent());
        Files.createFile(jar);

        assertThat(ProfileIdentitySpringE2EIT.resolveIdentityJar(null, profileModule))
                .isEqualTo(jar.toAbsolutePath().normalize());
    }

    @Test
    void reportsActionableErrorWhenIdentityJarIsUnavailable() {
        assertThatThrownBy(() -> ProfileIdentitySpringE2EIT.resolveIdentityJar(null, Path.of("missing-profile")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("c05.identity.jar")
                .hasMessageContaining("identity-service")
                .hasMessageContaining("target");
    }
}
