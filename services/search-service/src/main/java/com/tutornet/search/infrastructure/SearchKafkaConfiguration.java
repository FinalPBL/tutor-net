package com.tutornet.search.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.adapter.in.messaging.*;
import com.tutornet.search.adapter.projection.ProjectionCodec;
import com.tutornet.search.application.port.in.ProjectionOperations;
import com.tutornet.search.domain.ProjectionSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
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
        // A negative partition lets the record key pick it, so the DLT needs no partition count matching the source.
        var recoverer = new DeadLetterPublishingRecoverer(
                kafka, (record, error) -> new TopicPartition(deadLetterTopic(record.topic()), -1));
        recoverer.setFailIfSendResultIsError(true);
        var backoff = new ExponentialBackOff(500, 2);
        backoff.setMaxInterval(5000);
        backoff.setMaxElapsedTime(20_000);
        var handler = new DefaultErrorHandler(recoverer, backoff);
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        factory.setCommonErrorHandler(handler);
        return factory;
    }

    /**
     * Search-owned {@code search.*} topics keep {@code <topic>.DLT}. An owner topic is read by other services too, so
     * Search's failures go to its own {@code search.<topic>.DLT} instead of a dead-letter topic shared with them.
     */
    static String deadLetterTopic(String topic) {
        return (topic.startsWith("search.") ? topic : "search." + topic) + ".DLT";
    }

    /**
     * The broker does not auto-create topics, and a failed dead-letter publish blocks the partition, so Search
     * declares every dead-letter topic it can publish to. Partition and replica counts follow the broker defaults.
     */
    @Bean
    KafkaAdmin.NewTopics searchDeadLetterTopics(SearchProperties properties) {
        return new KafkaAdmin.NewTopics(deadLetterTopics(properties).stream()
                .map(topic -> TopicBuilder.name(topic).build())
                .toArray(org.apache.kafka.clients.admin.NewTopic[]::new));
    }

    static List<String> deadLetterTopics(SearchProperties properties) {
        var topics = new ArrayList<String>();
        for (var source : ProjectionSource.values()) topics.add(source.topic());
        if (properties.legacyProfileEnabled()) topics.add(ProfileNotificationConsumer.TOPIC);
        if (properties.legacySkillEnabled()) topics.add(SkillNotificationConsumer.TOPIC);
        if (properties.legacyReputationEnabled()) topics.add(ReviewNotificationConsumer.TOPIC);
        if (properties.legacyOpportunityEnabled()) topics.add(MarketplaceNotificationConsumer.TOPIC);
        return topics.stream().map(SearchKafkaConfiguration::deadLetterTopic).toList();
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
