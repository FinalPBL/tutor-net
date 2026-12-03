package com.tutornet.identity.infrastructure.config;

import com.tutornet.identity.adapter.in.scheduling.IdentityMailDeliveryJob;
import com.tutornet.identity.adapter.out.mail.IdentityMailCipher;
import com.tutornet.identity.adapter.out.persistence.JdbcIdentityMailQueue;
import com.tutornet.identity.application.port.in.IdentityMailDelivery;
import com.tutornet.identity.application.port.out.*;
import com.tutornet.identity.application.usecase.IdentityMailDeliveryUseCase;
import com.tutornet.identity.platform.id.IdGenerator;
import com.tutornet.identity.platform.scheduling.JobRunner;
import java.time.Clock;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "identity.auth.enabled", havingValue = "true")
public class IdentityMailConfiguration {
    @Bean
    JdbcIdentityMailQueue identityMailQueue(
            JdbcTemplate jdbc,
            PlatformTransactionManager manager,
            Environment env,
            IdGenerator ids,
            Clock clock,
            IdentityAuthProperties p) {
        var tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return new JdbcIdentityMailQueue(
                jdbc,
                tx,
                new IdentityMailCipher(env.getRequiredProperty("identity.auth.mail-encryption-key")),
                ids,
                clock,
                Map.of(
                        "COMPLETE_REGISTRATION",
                        p.verificationTtl(),
                        "ACCOUNT_EXISTS",
                        p.verificationTtl(),
                        "VERIFY_EMAIL",
                        p.verificationTtl(),
                        "RESET_PASSWORD",
                        p.resetTtl(),
                        "CHANGE_EMAIL",
                        p.emailChangeTtl()));
    }

    @Bean
    IdentityMailDelivery identityMailDelivery(IdentityMailQueue queue, IdentityMailTransport transport, Clock clock) {
        return new IdentityMailDeliveryUseCase(queue, transport, clock);
    }

    @Bean
    IdentityMailDeliveryJob identityMailDeliveryJob(IdentityMailDelivery delivery, JobRunner runner) {
        return new IdentityMailDeliveryJob(delivery, runner);
    }
}
