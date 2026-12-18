package com.tutornet.scheduling.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.scheduling.application.port.out.LearningRelationshipVerifier;
import com.tutornet.scheduling.application.port.out.SchedulingActor;
import com.tutornet.scheduling.application.port.out.SchedulingEvents;
import com.tutornet.scheduling.application.port.out.SchedulingStore;
import com.tutornet.scheduling.platform.id.IdGenerator;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class SchedulingConfigurationContextTest {
    @Test
    void businessAndPlatformSchedulingConfigurationsCoexist() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getBeanFactory().registerSingleton("store", org.mockito.Mockito.mock(SchedulingStore.class));
            context.getBeanFactory()
                    .registerSingleton("relationships", org.mockito.Mockito.mock(LearningRelationshipVerifier.class));
            context.getBeanFactory().registerSingleton("actors", org.mockito.Mockito.mock(SchedulingActor.class));
            context.getBeanFactory().registerSingleton("events", org.mockito.Mockito.mock(SchedulingEvents.class));
            context.getBeanFactory().registerSingleton("ids", org.mockito.Mockito.mock(IdGenerator.class));
            context.getBeanFactory().registerSingleton("clock", Clock.systemUTC());

            context.register(
                    com.tutornet.scheduling.infrastructure.SchedulingConfiguration.class,
                    com.tutornet.scheduling.platform.scheduling.SchedulingConfiguration.class);
            context.refresh();

            assertThat(context.getBeanDefinitionNames())
                    .contains("schedulingBusinessConfiguration", "schedulingConfiguration");
        }
    }
}
