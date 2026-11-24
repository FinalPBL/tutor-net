package com.tutornet.socialcontent.platform.persistence;

import com.tutornet.socialcontent.platform.security.CurrentActorProvider;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing
public class JpaAuditingConfiguration {
    @Bean
    AuditorAware<String> platformAuditorAware(CurrentActorProvider actors) {
        return () -> {
            var actor = actors.current();
            return actor.authenticated() && actor.id() != null ? Optional.of(actor.id()) : Optional.empty();
        };
    }
}
