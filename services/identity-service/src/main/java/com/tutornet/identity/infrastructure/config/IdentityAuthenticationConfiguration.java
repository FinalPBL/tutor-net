package com.tutornet.identity.infrastructure.config;

import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.tutornet.identity.adapter.in.scheduling.UnverifiedAccountCleanupJob;
import com.tutornet.identity.adapter.out.mail.SmtpIdentityMail;
import com.tutornet.identity.adapter.out.persistence.JdbcAccountStore;
import com.tutornet.identity.adapter.out.persistence.JdbcIdentityStore;
import com.tutornet.identity.adapter.out.security.*;
import com.tutornet.identity.application.port.in.*;
import com.tutornet.identity.application.port.out.*;
import com.tutornet.identity.application.usecase.*;
import com.tutornet.identity.platform.id.IdGenerator;
import com.tutornet.identity.platform.scheduling.JobRunner;
import com.tutornet.identity.platform.security.RestAccessDeniedHandler;
import com.tutornet.identity.platform.security.RestAuthenticationEntryPoint;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.*;
import java.security.interfaces.*;
import java.security.spec.*;
import java.time.Clock;
import java.time.Duration;
import java.util.*;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.interceptor.*;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "identity.auth.enabled", havingValue = "true")
public class IdentityAuthenticationConfiguration {
    @Bean
    IdentityAuthProperties identityAuthProperties(org.springframework.core.env.Environment environment) {
        return org.springframework.boot.context.properties.bind.Binder.get(environment)
                .bind(
                        "identity.auth",
                        org.springframework.boot.context.properties.bind.Bindable.of(IdentityAuthProperties.class))
                .orElseThrow(() -> new IllegalArgumentException("identity.auth settings are required"));
    }

    @Bean
    IdentityStore identityStore(JdbcTemplate jdbc, IdGenerator ids) {
        return new JdbcIdentityStore(jdbc, ids);
    }

    @Bean
    AccountStore accountStore(JdbcTemplate jdbc, IdGenerator ids) {
        return new JdbcAccountStore(jdbc, ids);
    }

    @Bean
    PasswordProofThrottle passwordProofThrottle(Clock clock) {
        return new PasswordProofThrottle(clock);
    }

    @Bean
    AccountOperations accountOperations(
            IdentityStore identity,
            AccountStore store,
            PasswordHasher passwords,
            Clock clock,
            PasswordProofThrottle proofs,
            PlatformTransactionManager manager) {
        var source = new NameMatchTransactionAttributeSource();
        source.addTransactionalMethod("*", new RuleBasedTransactionAttribute());
        var read = new RuleBasedTransactionAttribute();
        read.setReadOnly(true);
        for (String method : List.of(
                "session",
                "sessions",
                "userSessions",
                "permissions",
                "rolePermissions",
                "users",
                "user",
                "roles",
                "role",
                "userRoles",
                "accessContext")) source.addTransactionalMethod(method, read);
        var advice = new TransactionInterceptor();
        advice.setTransactionManager(manager);
        advice.setTransactionAttributeSource(source);
        var proxy = new ProxyFactory(new AccountUseCase(identity, store, passwords, clock, proofs));
        proxy.addAdvice(advice);
        return (AccountOperations) proxy.getProxy();
    }

    @Bean
    UnverifiedAccountCleanupJob unverifiedAccountCleanupJob(
            JdbcTemplate jdbc,
            PlatformTransactionManager manager,
            JobRunner runner,
            IdentityAuthProperties p,
            Clock clock) {
        return new UnverifiedAccountCleanupJob(
                jdbc, new TransactionTemplate(manager), runner, p.verificationTtl(), clock);
    }

    @Bean
    com.tutornet.identity.adapter.in.scheduling.ExpiredTokenCleanupJob expiredTokenCleanupJob(
            AuthOperations auth, JobRunner runner) {
        return new com.tutornet.identity.adapter.in.scheduling.ExpiredTokenCleanupJob(auth, runner);
    }

    @Bean
    PasswordHasher identityPasswords() {
        return new IdentityPasswordHasher();
    }

    @Bean
    @ConditionalOnMissingBean(IdentityMailTransport.class)
    IdentityMailTransport identityMailTransport(JavaMailSender sender, IdentityAuthProperties p) {
        return new SmtpIdentityMail(sender, p.mailFrom(), p.verificationUrl(), p.resetUrl());
    }

    @Bean
    RSAKey identitySigningKey(IdentityAuthProperties p) throws GeneralSecurityException {
        KeyFactory factory = KeyFactory.getInstance("RSA");
        RSAPrivateKey privateKey = parsePrivateKey(factory, p.privateKey());
        RSAPublicKey publicKey = parsePublicKey(factory, p.publicKey());
        if (publicKey.getModulus().bitLength() < 2048 || !publicKey.getModulus().equals(privateKey.getModulus()))
            throw new IllegalArgumentException("RSA keys must match and be at least 2048 bits");
        return new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .keyID(p.keyId())
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(com.nimbusds.jose.JWSAlgorithm.RS256)
                .build();
    }

    private static RSAPrivateKey parsePrivateKey(KeyFactory factory, String configured)
            throws GeneralSecurityException {
        try {
            return (RSAPrivateKey) factory.generatePrivate(new PKCS8EncodedKeySpec(pem(configured, "PRIVATE KEY")));
        } catch (GeneralSecurityException ex) {
            throw keyFormatException(configured, "PRIVATE KEY");
        }
    }

    private static RSAPublicKey parsePublicKey(KeyFactory factory, String configured) throws GeneralSecurityException {
        try {
            return (RSAPublicKey) factory.generatePublic(new X509EncodedKeySpec(pem(configured, "PUBLIC KEY")));
        } catch (GeneralSecurityException ex) {
            throw keyFormatException(configured, "PUBLIC KEY");
        }
    }

    private static byte[] pem(String configured, String type) {
        boolean inline = looksInline(configured);
        String pem;
        try {
            pem = inline ? configured : Files.readString(Path.of(configured));
        } catch (Exception ex) {
            throw keyFormatException(configured, type);
        }
        pem = pem.replace("\\n", "\n").replace("\r\n", "\n").trim();
        String begin = "-----BEGIN " + type + "-----";
        String end = "-----END " + type + "-----";
        if (!pem.startsWith(begin) || !pem.endsWith(end)) throw keyFormatException(configured, type);
        try {
            return Base64.getMimeDecoder()
                    .decode(pem.substring(begin.length(), pem.length() - end.length())
                            .trim());
        } catch (IllegalArgumentException ex) {
            throw keyFormatException(configured, type);
        }
    }

    private static boolean looksInline(String configured) {
        return configured.contains("-----BEGIN ")
                || configured.contains("\n")
                || configured.contains("\r")
                || configured.contains("\\n");
    }

    private static IllegalArgumentException keyFormatException(String configured, String type) {
        return new IllegalArgumentException(
                looksInline(configured) ? "Invalid inline " + type + " PEM" : "Invalid " + type + " key file");
    }

    @Bean
    PublicSigningKeys publicSigningKeys(RSAKey key) {
        return () -> new JWKSet(key.toPublicJWK()).toJSONObject();
    }

    @Bean
    AuthTokens authTokens(RSAKey key, IdGenerator ids, IdentityAuthProperties p) {
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        return new IdentityTokenIssuer(encoder, ids, p.issuer(), p.audience(), p.keyId(), p.accessTtl());
    }

    @Bean
    AuthOperations authOperations(
            IdentityStore store,
            PasswordHasher passwords,
            AuthTokens tokens,
            IdentityMail mail,
            IdentityProvisioningEventPublisher provisioningEvents,
            Clock clock,
            IdentityAuthProperties p,
            PlatformTransactionManager manager) {
        var target = new AuthenticationUseCase(
                store,
                passwords,
                tokens,
                mail,
                provisioningEvents,
                clock,
                p.accessTtl(),
                p.refreshTtl(),
                p.verificationTtl(),
                p.resetTtl());
        var attribute = new RuleBasedTransactionAttribute();
        attribute.setRollbackRules(List.of(new NoRollbackRuleAttribute(RefreshReuseException.class)));
        var source = new NameMatchTransactionAttributeSource();
        source.addTransactionalMethod("*", attribute);
        var read = new RuleBasedTransactionAttribute();
        read.setReadOnly(true);
        source.addTransactionalMethod("me", read);
        var advice = new TransactionInterceptor();
        advice.setTransactionManager(manager);
        advice.setTransactionAttributeSource(source);
        ProxyFactory proxy = new ProxyFactory(target);
        proxy.addAdvice(advice);
        return (AuthOperations) proxy.getProxy();
    }

    @Bean
    JwtDecoder identityJwtDecoder(RSAKey key, IdentityStore store, IdentityAuthProperties p, Clock clock)
            throws Exception {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey())
                .validateType(false)
                .build();
        JwtTimestampValidator time = new JwtTimestampValidator(Duration.ZERO);
        time.setClock(clock);
        OAuth2TokenValidator<Jwt> claims = jwt -> {
            try {
                Number version = jwt.getClaim("auth_version");
                boolean valid = "at+jwt".equals(jwt.getHeaders().get("typ"))
                        && jwt.getExpiresAt() != null
                        && jwt.getIssuedAt() != null
                        && !jwt.getIssuedAt().isAfter(clock.instant())
                        && jwt.getAudience().contains(p.audience())
                        && version != null
                        && store.sessionActive(
                                UUID.fromString(jwt.getSubject()),
                                UUID.fromString(jwt.getClaimAsString("sid")),
                                version.longValue(),
                                clock.instant());
                if (valid) return OAuth2TokenValidatorResult.success();
            } catch (IllegalArgumentException | NullPointerException | ClassCastException e) {
                /* malformed claims */
            }
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Invalid or revoked access token", null));
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(time, new JwtIssuerValidator(p.issuer()), claims));
        return decoder;
    }

    @Bean
    @Order(1)
    SecurityFilterChain identityAuthChain(
            HttpSecurity http,
            JwtDecoder identityJwtDecoder,
            RestAuthenticationEntryPoint entry,
            RestAccessDeniedHandler denied,
            Clock clock,
            org.springframework.core.env.Environment env,
            com.tutornet.identity.platform.security.RestSecurityErrorWriter errors)
            throws Exception {
        http.addFilterBefore(
                new com.tutornet.identity.adapter.in.web.auth.AuthenticationRateLimitFilter(
                        clock,
                        errors,
                        env.getProperty("identity.auth.rate-limit.attempts-per-minute", Integer.class, 20),
                        env.getProperty("identity.auth.rate-limit.mail-attempts-per-minute", Integer.class, 5),
                        env.getProperty("identity.auth.rate-limit.max-clients", Integer.class, 10000),
                        env.getProperty("identity.auth.rate-limit.total-per-minute", Integer.class, 1000)),
                org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class);
        return http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.requestMatchers(HttpMethod.GET, "/actuator/health")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/actuator/health/liveness",
                                "/actuator/health/readiness")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/.well-known/jwks.json")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/usernames/*/availability")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/auth/google",
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/logout",
                                "/api/v1/auth/verification/request",
                                "/api/v1/auth/verification/confirm",
                                "/api/v1/auth/password/reset/request",
                                "/api/v1/auth/password/reset/confirm",
                                "/api/v1/auth/token/refresh",
                                "/api/v1/auth/email-verifications/resend",
                                "/api/v1/auth/email-verifications/confirm",
                                "/api/v1/auth/password-reset-requests",
                                "/api/v1/auth/password-resets/confirm")
                        .permitAll()
                        .requestMatchers("/api/v1/users/me", "/api/v1/users/me/**", "/api/v1/admin/**")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/me")
                        .authenticated()
                        .anyRequest()
                        .denyAll())
                .oauth2ResourceServer(o -> o.jwt(j -> j.decoder(identityJwtDecoder))
                        .authenticationEntryPoint(entry)
                        .accessDeniedHandler(denied))
                .exceptionHandling(e -> e.authenticationEntryPoint(entry).accessDeniedHandler(denied))
                .build();
    }
}
