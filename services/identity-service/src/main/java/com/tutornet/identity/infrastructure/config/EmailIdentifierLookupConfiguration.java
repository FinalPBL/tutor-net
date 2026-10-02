package com.tutornet.identity.infrastructure.config;

import com.tutornet.identity.application.port.in.FindEmailIdentifier;
import com.tutornet.identity.application.port.out.AccountIdentifierReader;
import com.tutornet.identity.identity.application.EmailIdentifierLookup;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class EmailIdentifierLookupConfiguration {
    @Bean
    public FindEmailIdentifier findEmailIdentifier(AccountIdentifierReader identifiers) {
        return new EmailIdentifierLookup(identifiers);
    }
}
