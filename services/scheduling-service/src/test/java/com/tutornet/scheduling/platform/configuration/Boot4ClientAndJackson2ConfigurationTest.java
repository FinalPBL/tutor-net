package com.tutornet.scheduling.platform.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.tutornet.scheduling.platform.httpclient.RestClientConfiguration;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.jackson2.autoconfigure.Jackson2AutoConfiguration;
import org.springframework.boot.jackson2.autoconfigure.Jackson2Properties;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.client.RestClient;

class Boot4ClientAndJackson2ConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(context -> {
                try {
                    for (PropertySource<?> source : new YamlPropertySourceLoader()
                            .load("application", new ClassPathResource("application.yml"))) {
                        context.getEnvironment().getPropertySources().addLast(source);
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            })
            .withConfiguration(
                    AutoConfigurations.of(Jackson2AutoConfiguration.class, RestClientAutoConfiguration.class))
            .withUserConfiguration(HttpClientPropertiesBinding.class, RestClientConfiguration.class);

    @Test
    void bindsApplicationYamlJackson2PropertiesAndWiresPlatformRestClient() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(Jackson2Properties.class);
            assertThat(context).hasSingleBean(ObjectMapper.class);
            assertThat(context).hasSingleBean(RestClient.Builder.class);
            assertThat(context).hasSingleBean(RestClient.class);

            Jackson2Properties jackson2 = context.getBean(Jackson2Properties.class);
            assertThat(jackson2.getTimeZone()).isNotNull();
            assertThat(jackson2.getTimeZone().getID()).isEqualTo("UTC");
            assertThat(jackson2.getSerialization())
                    .containsEntry(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, Boolean.FALSE);

            ObjectMapper mapper = context.getBean(ObjectMapper.class);
            assertThat(mapper.getSerializationConfig().getTimeZone().getID()).isEqualTo("UTC");
            assertThat(mapper.isEnabled(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS))
                    .isFalse();
            assertThat(mapper.writeValueAsString(Instant.EPOCH)).isEqualTo("\"1970-01-01T00:00:00Z\"");
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(HttpClientProperties.class)
    static class HttpClientPropertiesBinding {}
}
