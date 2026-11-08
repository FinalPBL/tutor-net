package com.tutornet.profile.infrastructure;

import com.tutornet.profile.platform.id.IdGenerator;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ProfileTechnicalConfiguration {
    @Bean
    Supplier<UUID> profileIds(IdGenerator ids) {
        return ids::nextId;
    }
}
