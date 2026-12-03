package com.tutornet.identity.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.identity.adapter.in.messaging.ProfileTutorVerificationConsumer;
import com.tutornet.identity.application.port.in.AccountOperations;
import com.tutornet.identity.platform.persistence.inbox.InboxService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Become a Tutor: grants or revokes TUTOR from Profile's verification decisions. Off by default; when enabled it
 * requires Kafka (consumer and DLT) and the inbox (exactly-once application), and fails at startup otherwise.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "identity.tutor-verification", name = "enabled", havingValue = "true")
public class IdentityTutorVerificationConfiguration {
    @Bean
    ProfileTutorVerificationConsumer profileTutorVerificationConsumer(
            Environment env, ObjectMapper json, ObjectProvider<InboxService> inbox, AccountOperations accounts) {
        if (!env.getProperty("platform.messaging.kafka.enabled", Boolean.class, false))
            throw new IllegalStateException("identity.tutor-verification requires platform.messaging.kafka.enabled");
        InboxService service = inbox.getIfAvailable();
        if (service == null)
            throw new IllegalStateException("identity.tutor-verification requires platform.messaging.inbox.enabled");
        String topic = env.getProperty("identity.tutor-verification.topic", "profile.events.v1");
        return new ProfileTutorVerificationConsumer(json, service, accounts, topic);
    }
}
