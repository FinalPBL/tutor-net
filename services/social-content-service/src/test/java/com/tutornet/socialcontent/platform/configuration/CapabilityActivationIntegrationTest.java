package com.tutornet.socialcontent.platform.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.socialcontent.platform.clientlog.ClientLogIngestionService;
import com.tutornet.socialcontent.platform.clientlog.ClientLogRateLimiter;
import com.tutornet.socialcontent.platform.clientlog.DefaultClientLogRateLimiter;
import com.tutornet.socialcontent.platform.idempotency.IdempotencyFilter;
import com.tutornet.socialcontent.platform.idempotency.IdempotencyRecordRepository;
import com.tutornet.socialcontent.platform.idempotency.IdempotencyStore;
import com.tutornet.socialcontent.platform.idempotency.IdempotencySupport;
import com.tutornet.socialcontent.platform.persistence.inbox.InboxEventRepository;
import com.tutornet.socialcontent.platform.persistence.inbox.InboxService;
import com.tutornet.socialcontent.platform.persistence.outbox.OutboxEventRepository;
import com.tutornet.socialcontent.platform.persistence.outbox.OutboxPersistenceService;
import com.tutornet.socialcontent.platform.persistence.outbox.OutboxPublisherJob;
import com.tutornet.socialcontent.platform.persistence.outbox.OutboxService;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.jpa.EntityManagerFactoryBuilder;
import org.springframework.boot.jpa.autoconfigure.EntityManagerFactoryBuilderCustomizer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.orm.jpa.persistenceunit.MutablePersistenceUnitInfo;
import org.springframework.orm.jpa.persistenceunit.PersistenceUnitPostProcessor;

class CapabilityActivationIntegrationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(FlywayCapabilityConfiguration.class, CapabilityJpaConfiguration.class);

    @Test
    void flywayCustomizerAddsCoreWhenMissingAndPreservesServiceOrder() {
        FlywayCapabilityConfiguration configuration = new FlywayCapabilityConfiguration();
        var customizer = configuration.flywayCapabilityCustomizer(false, false, false);
        FluentConfiguration flyway = mock(FluentConfiguration.class);
        when(flyway.getLocations()).thenReturn(new org.flywaydb.core.api.Location[] {
            new org.flywaydb.core.api.Location("classpath:db/migration/service-a"),
            new org.flywaydb.core.api.Location("classpath:db/migration/service-b")
        });

        customizer.customize(flyway);

        verify(flyway).locations(new String[] {
            "classpath:db/migration/service-a", "classpath:db/migration/service-b", "classpath:db/migration/core"
        });
    }

    @Test
    void flywayCustomizerRemovesDisabledPreconfiguredOptionalLocations() {
        FlywayCapabilityConfiguration configuration = new FlywayCapabilityConfiguration();
        var customizer = configuration.flywayCapabilityCustomizer(false, false, false);
        FluentConfiguration flyway = mock(FluentConfiguration.class);
        when(flyway.getLocations()).thenReturn(new org.flywaydb.core.api.Location[] {
            new org.flywaydb.core.api.Location("classpath:db/migration/service"),
            new org.flywaydb.core.api.Location("classpath:db/migration/optional/idempotency"),
            new org.flywaydb.core.api.Location("classpath:db/migration/optional/outbox"),
            new org.flywaydb.core.api.Location("classpath:db/migration/optional/inbox")
        });

        customizer.customize(flyway);

        verify(flyway).locations(new String[] {"classpath:db/migration/service", "classpath:db/migration/core"});
    }

    @Test
    void flywayCustomizerPreservesConfiguredOptionalOrderAndAppendsMissingLocations() {
        FlywayCapabilityConfiguration configuration = new FlywayCapabilityConfiguration();
        var customizer = configuration.flywayCapabilityCustomizer(true, true, true);
        FluentConfiguration flyway = mock(FluentConfiguration.class);
        when(flyway.getLocations()).thenReturn(new org.flywaydb.core.api.Location[] {
            new org.flywaydb.core.api.Location("classpath:db/migration/service"),
            new org.flywaydb.core.api.Location("classpath:db/migration/core"),
            new org.flywaydb.core.api.Location("classpath:db/migration/optional/outbox"),
            new org.flywaydb.core.api.Location("classpath:db/migration/optional/outbox")
        });

        customizer.customize(flyway);

        verify(flyway).locations(new String[] {
            "classpath:db/migration/service",
            "classpath:db/migration/core",
            "classpath:db/migration/optional/outbox",
            "classpath:db/migration/optional/idempotency",
            "classpath:db/migration/optional/inbox"
        });
    }

    @Test
    void flywayCustomizerPreservesConfiguredOrderAndDeduplicatesLocations() {
        FlywayCapabilityConfiguration configuration = new FlywayCapabilityConfiguration();
        var customizer = configuration.flywayCapabilityCustomizer(true, true, true);
        FluentConfiguration flyway = mock(FluentConfiguration.class);
        when(flyway.getLocations()).thenReturn(new org.flywaydb.core.api.Location[] {
            new org.flywaydb.core.api.Location("classpath:db/migration/service-a"),
            new org.flywaydb.core.api.Location("classpath:db/migration/optional/outbox"),
            new org.flywaydb.core.api.Location("classpath:db/migration/core"),
            new org.flywaydb.core.api.Location("classpath:db/migration/optional/idempotency"),
            new org.flywaydb.core.api.Location("classpath:db/migration/core"),
            new org.flywaydb.core.api.Location("classpath:db/migration/optional/outbox"),
            new org.flywaydb.core.api.Location("classpath:db/migration/service-b"),
            new org.flywaydb.core.api.Location("classpath:db/migration/optional/inbox")
        });

        customizer.customize(flyway);

        verify(flyway).locations(new String[] {
            "classpath:db/migration/service-a",
            "classpath:db/migration/optional/outbox",
            "classpath:db/migration/core",
            "classpath:db/migration/optional/idempotency",
            "classpath:db/migration/service-b",
            "classpath:db/migration/optional/inbox"
        });
    }

    @Test
    void clientLoggingEnabledConstructsIngestionServiceWithFullConstructor() {
        new ApplicationContextRunner()
                .withUserConfiguration(ClientLogIngestionService.class)
                .withBean(com.tutornet.socialcontent.platform.logging.PlatformEventLogger.class, () -> mock())
                .withBean(
                        com.tutornet.socialcontent.platform.logging.LogSanitizer.class,
                        com.tutornet.socialcontent.platform.logging.LogSanitizer::new)
                .withBean(java.time.Clock.class, java.time.Clock::systemUTC)
                .withBean(ObservabilityProperties.class, () -> new ObservabilityProperties(null, null, null))
                .withBean(com.tutornet.socialcontent.platform.security.CurrentActorProvider.class, () -> () -> null)
                .withPropertyValues(
                        "platform.observability.client-logging.enabled=true",
                        "spring.application.name=template-test",
                        "platform.environment=test")
                .run(context -> {
                    assertThat(context).hasSingleBean(ClientLogIngestionService.class);
                    assertThat(context.getBean(ClientLogIngestionService.class)).isNotNull();
                });
    }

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
        pui.addManagedClassName("com.tutornet.socialcontent.platform.idempotency.IdempotencyRecordJpaEntity");
        pui.addManagedClassName("com.tutornet.socialcontent.platform.persistence.outbox.OutboxEventJpaEntity");
        pui.addManagedClassName("com.tutornet.socialcontent.platform.persistence.inbox.InboxEventJpaEntity");
        pui.addManagedClassName("com.tutornet.socialcontent.domain.SampleEntity");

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
                        "com.tutornet.socialcontent.platform.idempotency.IdempotencyRecordJpaEntity",
                        "com.tutornet.socialcontent.platform.persistence.outbox.OutboxEventJpaEntity",
                        "com.tutornet.socialcontent.platform.persistence.inbox.InboxEventJpaEntity")
                .contains("com.tutornet.socialcontent.domain.SampleEntity");
    }

    @Test
    void jpaEntityIsolationRetainsOptionalEntitiesWhenEnabled() {
        CapabilityJpaConfiguration jpaConfiguration = new CapabilityJpaConfiguration();
        EntityManagerFactoryBuilderCustomizer customizer =
                jpaConfiguration.capabilityEntityManagerFactoryBuilderCustomizer(true, true, true);

        MutablePersistenceUnitInfo pui = new MutablePersistenceUnitInfo();
        pui.setPersistenceUnitName("default");
        pui.addManagedClassName("com.tutornet.socialcontent.platform.idempotency.IdempotencyRecordJpaEntity");
        pui.addManagedClassName("com.tutornet.socialcontent.platform.persistence.outbox.OutboxEventJpaEntity");
        pui.addManagedClassName("com.tutornet.socialcontent.platform.persistence.inbox.InboxEventJpaEntity");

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
                        "com.tutornet.socialcontent.platform.idempotency.IdempotencyRecordJpaEntity",
                        "com.tutornet.socialcontent.platform.persistence.outbox.OutboxEventJpaEntity",
                        "com.tutornet.socialcontent.platform.persistence.inbox.InboxEventJpaEntity");
    }
}
