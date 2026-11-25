package com.tutornet.review.infrastructure;

import com.tutornet.review.application.port.in.ReviewOperations;
import com.tutornet.review.application.port.out.*;
import com.tutornet.review.application.usecase.ReviewUseCase;
import com.tutornet.review.platform.id.IdGenerator;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ReviewConfiguration {
    @Bean
    ReviewOperations reviewOperations(
            ReviewStore store,
            ReviewEligibility eligibility,
            ReviewActor actors,
            ReviewEvents events,
            IdGenerator ids,
            Clock clock) {
        return new ReviewUseCase(store, eligibility, actors, events, ids::nextId, clock);
    }
}
