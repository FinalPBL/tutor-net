package com.tutornet.identity.infrastructure.config;

import com.tutornet.identity.adapter.out.persistence.JdbcIdentityLifecycleStore;
import com.tutornet.identity.adapter.out.security.GoogleIdTokenVerifier;
import com.tutornet.identity.application.port.in.IdentityLifecycleOperations;
import com.tutornet.identity.application.port.out.*;
import com.tutornet.identity.application.usecase.IdentityLifecycleUseCase;
import com.tutornet.identity.application.usecase.PasswordProofThrottle;
import com.tutornet.identity.platform.id.IdGenerator;
import java.time.Clock;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.interceptor.*;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "identity.auth.enabled", havingValue = "true")
public class IdentityLifecycleConfiguration {
    @Bean
    IdentityLifecycleStore identityLifecycleStore(JdbcTemplate jdbc, IdGenerator ids) {
        return new JdbcIdentityLifecycleStore(jdbc, ids);
    }

    @Bean
    @ConditionalOnMissingBean(GoogleIdentity.class)
    GoogleIdentity googleIdentity(Environment env, Clock clock) {
        Set<String> clients = Arrays.stream(
                        env.getProperty("identity.google.client-ids", "").split(","))
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
        // Spring's Nimbus decoder pins RS256 and fetches Google's rotating signing keys.
        var decoder = NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
                .build();
        return new GoogleIdTokenVerifier(decoder, clients, clock);
    }

    @Bean
    com.tutornet.identity.application.port.in.GoogleAuthenticationOperations googleAuthenticationOperations(
            GoogleIdentity google, IdentityLifecycleOperations lifecycle) {
        return new com.tutornet.identity.application.usecase.GoogleAuthenticationUseCase(google, lifecycle);
    }

    @Bean
    IdentityLifecycleOperations identityLifecycleOperations(
            IdentityStore identity,
            AccountStore accounts,
            IdentityLifecycleStore store,
            PasswordHasher passwords,
            AuthTokens tokens,
            IdentityMail mail,
            IdentityProvisioningEventPublisher provisioningEvents,
            Clock clock,
            IdentityAuthProperties p,
            PasswordProofThrottle proofs,
            PlatformTransactionManager manager) {
        var source = new NameMatchTransactionAttributeSource();
        source.addTransactionalMethod("*", new RuleBasedTransactionAttribute());
        var read = new RuleBasedTransactionAttribute();
        read.setReadOnly(true);
        source.addTransactionalMethod("accounts", read);
        source.addTransactionalMethod("availability", read);
        var advice = new TransactionInterceptor();
        advice.setTransactionManager(manager);
        advice.setTransactionAttributeSource(source);
        var proxy = new ProxyFactory(new IdentityLifecycleUseCase(
                identity,
                accounts,
                store,
                passwords,
                tokens,
                mail,
                provisioningEvents,
                clock,
                p.accessTtl(),
                p.refreshTtl(),
                p.emailChangeTtl(),
                proofs));
        proxy.addAdvice(advice);
        return (IdentityLifecycleOperations) proxy.getProxy();
    }
}
