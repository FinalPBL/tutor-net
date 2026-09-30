package com.tutornet.profile.infrastructure;

import com.tutornet.profile.application.port.in.command.InvalidEventException;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;

@Configuration
@ConditionalOnProperty(name = "platform.messaging.kafka.enabled", havingValue = "true")
public class ProfileKafkaConfiguration {
    @Bean
    SmartInitializingSingleton invalidProfileEvents(DefaultErrorHandler handler) {
        return () -> handler.addNotRetryableExceptions(InvalidEventException.class);
    }

    @Bean
    @org.springframework.context.annotation.Profile({"local", "test"})
    NewTopic identityTopic(@Value("${profile.identity-topic}") String t) {
        return TopicBuilder.name(t).partitions(1).replicas(1).build();
    }

    @Bean
    @org.springframework.context.annotation.Profile({"local", "test"})
    NewTopic profileTopic(@Value("${profile.events-topic}") String t) {
        return TopicBuilder.name(t).partitions(1).replicas(1).build();
    }

    @Bean
    @org.springframework.context.annotation.Profile({"local", "test"})
    NewTopic identityDlt(@Value("${profile.identity-topic}") String t) {
        return TopicBuilder.name(t + ".DLT").partitions(1).replicas(1).build();
    }
}
