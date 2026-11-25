package com.tutornet.profile.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.tutornet.profile.adapter.in.messaging.IdentityEventConsumer;
import com.tutornet.profile.adapter.out.messaging.NoopEventJournal;
import com.tutornet.profile.adapter.out.messaging.ProfileEventJournal;
import com.tutornet.profile.application.port.in.ProvisioningServicePort;
import com.tutornet.profile.platform.messaging.EventEnvelopeFactory;
import com.tutornet.profile.platform.persistence.outbox.OutboxService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

class EventAdapterActivationTest {
    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner().withUserConfiguration(Adapters.class, Dependencies.class);

    @Test
    void disabledMessagingUsesFailFastJournalAndDisablesKafkaConsumer() {
        contextRunner
                .withPropertyValues("platform.messaging.outbox.enabled=false", "platform.messaging.kafka.enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(NoopEventJournal.class);
                    assertThat(context).doesNotHaveBean(ProfileEventJournal.class);
                    assertThat(context).doesNotHaveBean(IdentityEventConsumer.class);
                });
    }

    @Test
    void enabledMessagingActivatesOutboxJournalAndIdentityConsumer() {
        contextRunner
                .withPropertyValues("platform.messaging.outbox.enabled=true", "platform.messaging.kafka.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(ProfileEventJournal.class);
                    assertThat(context).doesNotHaveBean(NoopEventJournal.class);
                    assertThat(context).hasSingleBean(IdentityEventConsumer.class);
                });
    }

    @Test
    void outboxSelectionIsIndependentOfAdapterImportOrder() {
        new ApplicationContextRunner()
                .withUserConfiguration(ReverseAdapters.class, Dependencies.class)
                .withPropertyValues("platform.messaging.outbox.enabled=true", "platform.messaging.kafka.enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(ProfileEventJournal.class);
                    assertThat(context).doesNotHaveBean(NoopEventJournal.class);
                    assertThat(context).doesNotHaveBean(IdentityEventConsumer.class);
                });
    }

    @Test
    void missingOutboxPropertySelectsFailFastJournal() {
        contextRunner
                .withPropertyValues("platform.messaging.kafka.enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(NoopEventJournal.class);
                    assertThat(context).doesNotHaveBean(ProfileEventJournal.class);
                });
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Import({ProfileEventJournal.class, NoopEventJournal.class, IdentityEventConsumer.class})
    static class Adapters {}

    @TestConfiguration(proxyBeanMethods = false)
    @Import({NoopEventJournal.class, ProfileEventJournal.class, IdentityEventConsumer.class})
    static class ReverseAdapters {}

    @TestConfiguration(proxyBeanMethods = false)
    static class Dependencies {
        @Bean
        OutboxService outboxService() {
            return mock(OutboxService.class);
        }

        @Bean
        EventEnvelopeFactory eventEnvelopeFactory() {
            return mock(EventEnvelopeFactory.class);
        }

        @Bean
        tools.jackson.databind.ObjectMapper identityEventMapper() {
            return mock(tools.jackson.databind.ObjectMapper.class);
        }

        @Bean
        ProvisioningServicePort provisioningService() {
            return mock(ProvisioningServicePort.class);
        }
    }
}
