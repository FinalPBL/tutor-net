package com.tutornet.identity.infrastructure.config;

import com.tutornet.identity.application.port.in.AuthenticateEmail;
import com.tutornet.identity.application.port.in.RegisterEmail;
import com.tutornet.identity.application.port.out.AccountIdentifierReader;
import com.tutornet.identity.application.port.out.LocalAccountRegistration;
import com.tutornet.identity.application.port.out.LocalLoginCredentials;
import com.tutornet.identity.application.usecase.AuthenticateEmailUseCase;
import com.tutornet.identity.application.usecase.RegisterEmailUseCase;
import com.tutornet.identity.authentication.application.PasswordService;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class IdentityConfiguration {
    @Bean
    public RegisterEmail registerEmail(
            AccountIdentifierReader identifiers,
            LocalAccountRegistration registration,
            PasswordService passwords,
            Clock clock) {
        return new RegisterEmailUseCase(identifiers, registration, passwords, clock);
    }

    @Bean
    public AuthenticateEmail authenticateEmail(LocalLoginCredentials credentials, PasswordService passwords) {
        return new AuthenticateEmailUseCase(credentials, passwords);
    }
}
