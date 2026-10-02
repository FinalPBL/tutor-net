package com.tutornet.identity.application.usecase;

import com.tutornet.identity.application.port.in.RegisterEmail;
import com.tutornet.identity.application.port.out.AccountIdentifierReader;
import com.tutornet.identity.application.port.out.LocalAccountRegistration;
import com.tutornet.identity.authentication.application.PasswordService;
import com.tutornet.identity.identity.domain.EmailIdentifierNormalizer;
import java.time.Clock;
import java.util.Objects;

public final class RegisterEmailUseCase implements RegisterEmail {
    private final AccountIdentifierReader identifiers;
    private final LocalAccountRegistration registration;
    private final PasswordService passwords;
    private final Clock clock;

    public RegisterEmailUseCase(
            AccountIdentifierReader identifiers,
            LocalAccountRegistration registration,
            PasswordService passwords,
            Clock clock) {
        this.identifiers = Objects.requireNonNull(identifiers, "identifiers");
        this.registration = Objects.requireNonNull(registration, "registration");
        this.passwords = Objects.requireNonNull(passwords, "passwords");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Result register(String email, String password) {
        var normalized = EmailIdentifierNormalizer.normalize(email);
        if (identifiers.findByNormalizedEmail(normalized.normalized()).isPresent()) {
            throw new EmailAlreadyRegisteredException();
        }
        var encoded = passwords.encodeNewPassword(password);
        var ids = registration.register(normalized.value(), encoded, clock.instant());
        return new Result(ids.userId(), ids.accountId());
    }
}
