package com.tutornet.marketplace.platform.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import com.tutornet.marketplace.platform.clientlog.ClientLogIngestionService;
import com.tutornet.marketplace.platform.clientlog.ClientLogRateLimiter;
import com.tutornet.marketplace.platform.clientlog.DefaultClientLogRateLimiter;
import com.tutornet.marketplace.platform.idempotency.IdempotencyFilter;
import com.tutornet.marketplace.platform.idempotency.IdempotencyRecordRepository;
import com.tutornet.marketplace.platform.idempotency.IdempotencyStore;
import com.tutornet.marketplace.platform.idempotency.IdempotencySupport;
import com.tutornet.marketplace.platform.persistence.inbox.InboxEventRepository;
import com.tutornet.marketplace.platform.persistence.inbox.InboxService;
import com.tutornet.marketplace.platform.persistence.outbox.OutboxEventRepository;
import com.tutornet.marketplace.platform.persistence.outbox.OutboxPersistenceService;
import com.tutornet.marketplace.platform.persistence.outbox.OutboxPublisherJob;
import com.tutornet.marketplace.platform.persistence.outbox.OutboxService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.jpa.EntityManagerFactoryBuilder;
import org.springframework.boot.jpa.autoconfigure.EntityManagerFactoryBuilderCustomizer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.orm.jpa.persistenceunit.MutablePersistenceUnitInfo;
import org.springframework.orm.jpa.persistenceunit.PersistenceUnitPostProcessor;
import javax.sql.DataSource;

class CapabilityActivationIntegrationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withBean(DataSource.class, () -> mock(DataSource.class))
            .withUserConfiguration(FlywayCapabilityConfiguration.class, CapabilityJpaConfiguration.class);

    @Test
    void optionalCapabilitiesDisabledByDefault() {
        contextRunner
                .withPropertyValues(
                        "platform.idempotency.enabled=false",
                        "platform.messaging.outbox.enabled=false",
                        "platform.messaging.inbox.enabled=false",
                        "platform.observability.client-logging.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(IdempotencyFilter.class);
                    assertThat(context).doesNotHaveBean(IdempotencyStore.class);
                    assertThat(context).doesNotHaveBean(IdempotencyRecordRepository.class);
                    assertThat(context).doesNotHaveBean(IdempotencySupport.class);
                    assertThat(context).doesNotHaveBean(OutboxService.class);
                    assertThat(context).doesNotHaveBean(OutboxPersistenceService.class);
                    assertThat(context).doesNotHaveBean(OutboxPublisherJob.class);
                    assertThat(context).doesNotHaveBean(OutboxEventRepository.class);
                    assertThat(context).doesNotHaveBean(InboxService.class);
                    assertThat(context).doesNotHaveBean(InboxEventRepository.class);
                    assertThat(context).doesNotHaveBean(ClientLogIngestionService.class);
                    assertThat(context).doesNotHaveBean(ClientLogRateLimiter.class);
                    assertThat(context).doesNotHaveBean(DefaultClientLogRateLimiter.class);
                });
    }

    @Test
    void coreOnlyAllOptionalDisabled() {
        contextRunner
                .withPropertyValues(
                        "platform.idempotency.enabled=false",
                        "platform.messaging.outbox.enabled=false",
                        "platform.messaging.inbox.enabled=false",
                        "platform.observability.client-logging.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(IdempotencySupport.class);
                    assertThat(context).doesNotHaveBean(IdempotencyStore.class);
                    assertThat(context).doesNotHaveBean(IdempotencyFilter.class);
                    assertThat(context).doesNotHaveBean(OutboxService.class);
                    assertThat(context).doesNotHaveBean(OutboxPersistenceService.class);
                    assertThat(context).doesNotHaveBean(OutboxPublisherJob.class);
                    assertThat(context).doesNotHaveBean(InboxService.class);
                    assertThat(context).doesNotHaveBean(ClientLogIngestionService.class);
                    assertThat(context).doesNotHaveBean(ClientLogRateLimiter.class);
                });
    }

    @Test
    void coreAndIdempotency() {
        contextRunner
                .withPropertyValues(
                        "platform.idempotency.enabled=true",
                        "platform.messaging.outbox.enabled=false",
                        "platform.messaging.inbox.enabled=false",
                        "platform.observability.client-logging.enabled=false")
                .run(context -> {
                    assertThat(context.containsBean("flywayCapabilityCustomizer"))
                            .isTrue();
                    assertThat(context.containsBean("capabilityEntityManagerFactoryBuilderCustomizer"))
                            .isTrue();
                });
    }

    @Test
    void coreAndOutbox() {
        contextRunner
                .withPropertyValues(
                        "platform.idempotency.enabled=false",
                        "platform.messaging.outbox.enabled=true",
                        "platform.messaging.inbox.enabled=false",
                        "platform.observability.client-logging.enabled=false")
                .run(context -> {
                    assertThat(context.containsBean("flywayCapabilityCustomizer"))
                            .isTrue();
                    assertThat(context.containsBean("capabilityEntityManagerFactoryBuilderCustomizer"))
                            .isTrue();
                });
    }

    @Test
    void coreAndInbox() {
        contextRunner
                .withPropertyValues(
                        "platform.idempotency.enabled=false",
                        "platform.messaging.outbox.enabled=false",
                        "platform.messaging.inbox.enabled=true",
                        "platform.observability.client-logging.enabled=false")
                .run(context -> {
                    assertThat(context.containsBean("flywayCapabilityCustomizer"))
                            .isTrue();
                    assertThat(context.containsBean("capabilityEntityManagerFactoryBuilderCustomizer"))
                            .isTrue();
                });
    }

    @Test
    void coreAndIdempotencyAndOutbox() {
        contextRunner
                .withPropertyValues(
                        "platform.idempotency.enabled=true",
                        "platform.messaging.outbox.enabled=true",
                        "platform.messaging.inbox.enabled=false",
                        "platform.observability.client-logging.enabled=false")
                .run(context -> {
                    assertThat(context.containsBean("flywayCapabilityCustomizer"))
                            .isTrue();
                    assertThat(context.containsBean("capabilityEntityManagerFactoryBuilderCustomizer"))
                            .isTrue();
                });
    }

    @Test
    void optionalCapabilitiesConfigurableWhenEnabled() {
        contextRunner
                .withPropertyValues(
                        "platform.idempotency.enabled=true",
                        "platform.messaging.outbox.enabled=true",
                        "platform.messaging.inbox.enabled=true")
                .run(context -> {
                    assertThat(context.containsBean("flywayCapabilityCustomizer"))
                            .isTrue();
                    assertThat(context.containsBean("capabilityEntityManagerFactoryBuilderCustomizer"))
                            .isTrue();
                });
    }

    @Test
    void jpaEntityIsolationRemovesOptionalEntitiesWhenDisabled() {
        CapabilityJpaConfiguration jpaConfiguration = new CapabilityJpaConfiguration();
        EntityManagerFactoryBuilderCustomizer customizer =
                jpaConfiguration.capabilityEntityManagerFactoryBuilderCustomizer(false, false, false);

        MutablePersistenceUnitInfo pui = new MutablePersistenceUnitInfo();
        pui.setPersistenceUnitName("default");
        pui.addManagedClassName("com.tutornet.marketplace.platform.idempotency.IdempotencyRecordJpaEntity");
        pui.addManagedClassName("com.tutornet.marketplace.platform.persistence.outbox.OutboxEventJpaEntity");
        pui.addManagedClassName("com.tutornet.marketplace.platform.persistence.inbox.InboxEventJpaEntity");
        pui.addManagedClassName("com.tutornet.marketplace.domain.SampleEntity");

        EntityManagerFactoryBuilder builder = mock(EntityManagerFactoryBuilder.class);
        doAnswer(invocation -> {
                    Object arg = invocation.getArgument(0);
                    if (arg instanceof PersistenceUnitPostProcessor processor) {
                        processor.postProcessPersistenceUnitInfo(pui);
                    } else if (arg instanceof PersistenceUnitPostProcessor[] processors) {
                        for (PersistenceUnitPostProcessor processor : processors) {
                            processor.postProcessPersistenceUnitInfo(pui);
                        }
                    }
                    return null;
                })
                .when(builder)
                .setPersistenceUnitPostProcessors(any());

        customizer.customize(builder);

        assertThat(pui.getManagedClassNames())
                .doesNotContain(
                        "com.tutornet.marketplace.platform.idempotency.IdempotencyRecordJpaEntity",
                        "com.tutornet.marketplace.platform.persistence.outbox.OutboxEventJpaEntity",
                        "com.tutornet.marketplace.platform.persistence.inbox.InboxEventJpaEntity")
                .contains("com.tutornet.marketplace.domain.SampleEntity");
    }

    @Test
    void jpaEntityIsolationRetainsOptionalEntitiesWhenEnabled() {
        CapabilityJpaConfiguration jpaConfiguration = new CapabilityJpaConfiguration();
        EntityManagerFactoryBuilderCustomizer customizer =
                jpaConfiguration.capabilityEntityManagerFactoryBuilderCustomizer(true, true, true);

        MutablePersistenceUnitInfo pui = new MutablePersistenceUnitInfo();
        pui.setPersistenceUnitName("default");
        pui.addManagedClassName("com.tutornet.marketplace.platform.idempotency.IdempotencyRecordJpaEntity");
        pui.addManagedClassName("com.tutornet.marketplace.platform.persistence.outbox.OutboxEventJpaEntity");
        pui.addManagedClassName("com.tutornet.marketplace.platform.persistence.inbox.InboxEventJpaEntity");

        EntityManagerFactoryBuilder builder = mock(EntityManagerFactoryBuilder.class);
        doAnswer(invocation -> {
                    Object arg = invocation.getArgument(0);
                    if (arg instanceof PersistenceUnitPostProcessor processor) {
                        processor.postProcessPersistenceUnitInfo(pui);
                    } else if (arg instanceof PersistenceUnitPostProcessor[] processors) {
                        for (PersistenceUnitPostProcessor processor : processors) {
                            processor.postProcessPersistenceUnitInfo(pui);
                        }
                    }
                    return null;
                })
                .when(builder)
                .setPersistenceUnitPostProcessors(any());

        customizer.customize(builder);

        assertThat(pui.getManagedClassNames())
                .contains(
                        "com.tutornet.marketplace.platform.idempotency.IdempotencyRecordJpaEntity",
                        "com.tutornet.marketplace.platform.persistence.outbox.OutboxEventJpaEntity",
                        "com.tutornet.marketplace.platform.persistence.inbox.InboxEventJpaEntity");
    }
}
