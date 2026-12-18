package com.tutornet.scheduling.infrastructure;

import com.tutornet.scheduling.application.port.in.SchedulingOperations;
import com.tutornet.scheduling.application.port.out.LearningRelationshipVerifier;
import com.tutornet.scheduling.application.port.out.SchedulingActor;
import com.tutornet.scheduling.application.port.out.SchedulingEvents;
import com.tutornet.scheduling.application.port.out.SchedulingStore;
import com.tutornet.scheduling.application.usecase.SchedulingUseCase;
import com.tutornet.scheduling.platform.id.IdGenerator;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(value = "schedulingBusinessConfiguration", proxyBeanMethods = false)
public class SchedulingConfiguration {
    @Bean
    SchedulingOperations schedulingOperations(
            SchedulingStore store,
            LearningRelationshipVerifier relationships,
            SchedulingActor actors,
            SchedulingEvents events,
            IdGenerator ids,
            Clock clock) {
        return new SchedulingUseCase(store, relationships, actors, events, ids::nextId, clock);
    }
}
