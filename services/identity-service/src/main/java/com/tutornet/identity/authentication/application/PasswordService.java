package com.tutornet.identity.authentication.application;

import com.tutornet.identity.application.port.out.PasswordHasher;
import com.tutornet.identity.identity.domain.Account;
import com.tutornet.identity.identity.domain.AccountProvider;
import com.tutornet.identity.identity.domain.EncodedPassword;
import com.tutornet.identity.identity.domain.InvalidPasswordException;
import com.tutornet.identity.identity.domain.PasswordAlgorithm;
import com.tutornet.identity.identity.domain.PasswordCredential;
import com.tutornet.identity.identity.domain.PasswordPolicy;
import java.time.Clock;
import java.util.Objects;

public final class PasswordService {
    private final PasswordHasher hasher;
    private final Clock clock;

    public PasswordService(PasswordHasher hasher, Clock clock) {
        this.hasher = Objects.requireNonNull(hasher, "hasher");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public EncodedPassword encodeNewPassword(String rawPassword) {
        String normalized = PasswordPolicy.validateNewPassword(rawPassword);
        try {
            EncodedPassword encodedPassword = hasher.encode(normalized);
            if (encodedPassword == null) {
                throw new InvalidStoredCredentialException();
            }
            return encodedPassword;
        } catch (IllegalArgumentException error) {
            throw new InvalidStoredCredentialException();
        }
    }

    public PasswordCredential createCredential(Account account, String rawPassword) {
        Objects.requireNonNull(account, "account");
        if (account.getProvider() != AccountProvider.LOCAL) {
            throw new IllegalArgumentException("Password credentials require a LOCAL account");
        }
        return PasswordCredential.create(account, encodeNewPassword(rawPassword), clock.instant());
    }

    public boolean matches(String candidatePassword, PasswordCredential credential) {
        if (credential == null
                || credential.getAccount() == null
                || credential.getAccount().getProvider() != AccountProvider.LOCAL
                || credential.getPasswordChangedAt() == null
                || credential.getPasswordAlgorithm() != PasswordAlgorithm.BCRYPT) {
            throw new InvalidStoredCredentialException();
        }
        EncodedPassword encodedPassword = requireValidHash(credential.getPasswordHash());
        String normalized;
        try {
            normalized = PasswordPolicy.prepareVerificationCandidate(candidatePassword);
        } catch (InvalidPasswordException error) {
            return false;
        }
        try {
            return hasher.matches(normalized, encodedPassword);
        } catch (IllegalArgumentException error) {
            // Do not retain a cause that might contain input/hash from a hashing implementation.
            throw new InvalidStoredCredentialException();
        }
    }

    private static EncodedPassword requireValidHash(String hash) {
        try {
            return EncodedPassword.bcrypt(hash);
        } catch (IllegalArgumentException error) {
            throw new InvalidStoredCredentialException();
        }
    }
}
