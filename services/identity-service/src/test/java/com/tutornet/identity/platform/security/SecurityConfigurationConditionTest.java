package com.tutornet.identity.platform.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.identity.platform.configuration.SecurityProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class SecurityConfigurationConditionTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(SecurityConfiguration.class)
            .withBean(
                    SecurityProperties.class,
                    () -> new SecurityProperties(
                            SecurityProperties.Mode.DENY_ALL, false, List.of(), "", false))
            .withPropertyValues("identity.auth.enabled=true");

    @Test
    void identityAuthOwnsSecurityWiringWhenEnabled() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean("securityFilterChain");
            assertThat(context).doesNotHaveBean("jwtDecoder");
        });
    }
}
