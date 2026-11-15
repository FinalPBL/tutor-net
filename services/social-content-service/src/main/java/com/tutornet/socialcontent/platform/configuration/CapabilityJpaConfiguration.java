package com.tutornet.socialcontent.platform.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jpa.autoconfigure.EntityManagerFactoryBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CapabilityJpaConfiguration {

    @Bean
    public EntityManagerFactoryBuilderCustomizer capabilityEntityManagerFactoryBuilderCustomizer(
            @Value("${platform.idempotency.enabled:false}") boolean idempotencyEnabled,
            @Value("${platform.messaging.outbox.enabled:false}") boolean outboxEnabled,
            @Value("${platform.messaging.inbox.enabled:false}") boolean inboxEnabled) {
        return builder -> builder.setPersistenceUnitPostProcessors(pui -> {
            if (!idempotencyEnabled) {
                pui.getManagedClassNames()
                        .remove("com.tutornet.socialcontent.platform.idempotency.IdempotencyRecordJpaEntity");
            }
            if (!outboxEnabled) {
                pui.getManagedClassNames()
                        .remove("com.tutornet.socialcontent.platform.persistence.outbox.OutboxEventJpaEntity");
            }
            if (!inboxEnabled) {
                pui.getManagedClassNames()
                        .remove("com.tutornet.socialcontent.platform.persistence.inbox.InboxEventJpaEntity");
            }
        });
    }
}
