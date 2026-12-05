package com.tutornet.scheduling.platform.httpclient;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.scheduling.platform.configuration.HttpClientProperties;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.client.RestClient;

class SchedulingHttpClientStartupTest {
    @Test
    void bootSuppliesRestClientBuilderAndConfiguredJackson2Mapper() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(ClientConfiguration.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(RestClient.class);
                    var mapper = context.getBean(ObjectMapper.class);
                    assertThat(mapper.writeValueAsString(Instant.EPOCH)).isEqualTo("\"1970-01-01T00:00:00Z\"");
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(excludeName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
    @EnableConfigurationProperties(HttpClientProperties.class)
    @Import(RestClientConfiguration.class)
    static class ClientConfiguration {}
}
