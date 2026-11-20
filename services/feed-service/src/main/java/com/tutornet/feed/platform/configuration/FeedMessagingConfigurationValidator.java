package com.tutornet.feed.platform.configuration;

import com.tutornet.feed.platform.web.error.ConfigurationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class FeedMessagingConfigurationValidator implements ApplicationRunner {
    private final boolean kafkaEnabled;
    private final boolean inboxEnabled;

    public FeedMessagingConfigurationValidator(
            @Value("${platform.messaging.kafka.enabled:false}") boolean kafkaEnabled,
            @Value("${platform.messaging.inbox.enabled:false}") boolean inboxEnabled) {
        this.kafkaEnabled = kafkaEnabled;
        this.inboxEnabled = inboxEnabled;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (kafkaEnabled && !inboxEnabled) {
            throw new ConfigurationException("Feed Kafka consumption requires platform.messaging.inbox.enabled=true");
        }
    }
}
