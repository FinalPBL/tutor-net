package com.tutornet.identity.application.usecase;

import com.tutornet.identity.application.port.in.AuthenticateEmail;
import com.tutornet.identity.application.port.out.LocalLoginCredentials;
import com.tutornet.identity.authentication.application.PasswordService;
import com.tutornet.identity.identity.domain.EmailIdentifierNormalizer;
import com.tutornet.identity.identity.domain.UserStatus;
import java.util.Objects;

public final class AuthenticateEmailUseCase implements AuthenticateEmail {
    private final LocalLoginCredentials credentials;
    private final PasswordService passwords;

    public AuthenticateEmailUseCase(LocalLoginCredentials credentials, PasswordService passwords) {
        this.credentials = Objects.requireNonNull(credentials, "credentials");
        this.passwords = Objects.requireNonNull(passwords, "passwords");
    }

    @Override
    public Result authenticate(String email, String password) {
        String normalized = EmailIdentifierNormalizer.normalize(email).normalized();
        var candidate = credentials.findByNormalizedEmail(normalized).orElseThrow(AuthenticationRejectedException::new);
        boolean passwordMatches = passwords.matches(password, candidate.credential());
        if (!passwordMatches || !candidate.emailVerified() || candidate.status() != UserStatus.ACTIVE) {
            throw new AuthenticationRejectedException();
        }
        return new Result(candidate.userId(), candidate.accountId());
    }
}
