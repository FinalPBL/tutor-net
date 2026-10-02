package com.tutornet.identity.adapter.out.persistence.identity;

import com.tutornet.identity.application.port.out.LocalAccountRegistration;
import com.tutornet.identity.application.usecase.EmailAlreadyRegisteredException;
import com.tutornet.identity.identity.domain.Account;
import com.tutornet.identity.identity.domain.AccountIdentifier;
import com.tutornet.identity.identity.domain.AccountProvider;
import com.tutornet.identity.identity.domain.EncodedPassword;
import com.tutornet.identity.identity.domain.PasswordCredential;
import com.tutornet.identity.identity.domain.User;
import com.tutornet.identity.identity.domain.UserStatus;
import java.time.Instant;
import java.util.Objects;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class LocalAccountRegistrationAdapter implements LocalAccountRegistration {
    private static final String EMAIL_UNIQUE_CONSTRAINT = "uq_account_identifiers_type_normalized";

    private final UserRepository users;
    private final AccountRepository accounts;
    private final AccountIdentifierRepository identifiers;
    private final PasswordCredentialRepository credentials;

    public LocalAccountRegistrationAdapter(
            UserRepository users,
            AccountRepository accounts,
            AccountIdentifierRepository identifiers,
            PasswordCredentialRepository credentials) {
        this.users = Objects.requireNonNull(users, "users");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.identifiers = Objects.requireNonNull(identifiers, "identifiers");
        this.credentials = Objects.requireNonNull(credentials, "credentials");
    }

    @Override
    @Transactional
    public Ids register(String email, EncodedPassword password, Instant changedAt) {
        User user = users.save(new User(UserStatus.ACTIVE));
        Account account = accounts.save(new Account(user, AccountProvider.LOCAL, null));
        credentials.save(PasswordCredential.create(account, password, changedAt));
        try {
            // Flush here so a concurrent registration is translated before this method returns.
            identifiers.saveAndFlush(AccountIdentifier.email(account, email));
        } catch (DataIntegrityViolationException error) {
            if (isEmailUniqueViolation(error)) {
                throw new EmailAlreadyRegisteredException();
            }
            throw error;
        }
        return new Ids(user.getId(), account.getId());
    }

    private static boolean isEmailUniqueViolation(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && EMAIL_UNIQUE_CONSTRAINT.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }
}
