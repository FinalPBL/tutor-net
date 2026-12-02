package com.tutornet.search.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.adapter.in.messaging.*;
import com.tutornet.search.adapter.projection.ProjectionCodec;
import com.tutornet.search.application.port.in.ProjectionOperations;
import java.util.HashMap;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.*;
import org.springframework.kafka.listener.*;
import org.springframework.util.backoff.ExponentialBackOff;

@Configuration(proxyBeanMethods = false)
@ConditionalOnExpression("${search.enabled:false} && ${platform.messaging.kafka.enabled:false}")
public class SearchKafkaConfiguration {
    @Bean
    ConcurrentKafkaListenerContainerFactory<String, String> searchKafkaListenerFactory(
            ConsumerFactory<Object, Object> inherited, KafkaTemplate<Object, Object> kafka) {
        var properties = new HashMap<>(inherited.getConfigurationProperties());
        properties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        properties.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 10);
        var factory = new ConcurrentKafkaListenerContainerFactory<String, String>();
        factory.setConsumerFactory(
                new DefaultKafkaConsumerFactory<>(properties, new StringDeserializer(), new StringDeserializer()));
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        var recoverer = new DeadLetterPublishingRecoverer(
                kafka, (record, error) -> new TopicPartition(record.topic() + ".DLT", record.partition()));
        recoverer.setFailIfSendResultIsError(true);
        var backoff = new ExponentialBackOff(500, 2);
        backoff.setMaxInterval(5000);
        backoff.setMaxElapsedTime(20_000);
        var handler = new DefaultErrorHandler(recoverer, backoff);
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        factory.setCommonErrorHandler(handler);
        return factory;
    }

    @Bean
    SearchProjectionConsumer searchProjectionConsumer(
            ObjectMapper json, ProjectionCodec codec, ProjectionOperations operations) {
        return new SearchProjectionConsumer(json, codec, operations);
    }

    @Bean
    @ConditionalOnProperty(prefix = "search", name = "legacy-profile-enabled", havingValue = "true")
    ProfileNotificationConsumer profileNotificationConsumer(ObjectMapper json, ProjectionOperations operations) {
        return new ProfileNotificationConsumer(json, operations);
    }

    @Bean
    @ConditionalOnProperty(prefix = "search", name = "legacy-skill-enabled", havingValue = "true")
    SkillNotificationConsumer skillNotificationConsumer(ObjectMapper json, ProjectionOperations operations) {
        return new SkillNotificationConsumer(json, operations);
    }

    @Bean
    @ConditionalOnProperty(prefix = "search", name = "legacy-reputation-enabled", havingValue = "true")
    ReviewNotificationConsumer reviewNotificationConsumer(ObjectMapper json, ProjectionOperations operations) {
        return new ReviewNotificationConsumer(json, operations);
    }

    @Bean
    @ConditionalOnProperty(prefix = "search", name = "legacy-opportunity-enabled", havingValue = "true")
    MarketplaceNotificationConsumer marketplaceNotificationConsumer(
            ObjectMapper json, ProjectionOperations operations) {
        return new MarketplaceNotificationConsumer(json, operations);
    }
}
