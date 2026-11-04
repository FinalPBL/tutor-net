package com.tutornet.profile.platform.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.profile.platform.httpclient.RestClientConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.ObjectMapper;

class JacksonPlatformProductionConfigurationTest {

    @Test
    void bootManagedJacksonMapperWiresThePlatformRestClient() {
        new ApplicationContextRunner()
                .withConfiguration(
                        AutoConfigurations.of(JacksonAutoConfiguration.class, RestClientAutoConfiguration.class))
                .withUserConfiguration(RestClientConfiguration.class)
                .withBean(HttpClientProperties.class, () -> new HttpClientProperties(null, null))
                .withPropertyValues("spring.jackson.time-zone=UTC")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(ObjectMapper.class);
                    assertThat(context).doesNotHaveBean(com.fasterxml.jackson.databind.ObjectMapper.class);
                    assertThat(context).hasBean("platformRestClient");
                });
    }
}
