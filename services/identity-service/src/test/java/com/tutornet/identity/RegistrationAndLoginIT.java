package com.tutornet.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.identity.adapter.out.persistence.identity.AccountIdentifierRepository;
import com.tutornet.identity.adapter.out.persistence.identity.PasswordCredentialRepository;
import com.tutornet.identity.adapter.out.persistence.identity.UserRepository;
import com.tutornet.identity.application.port.in.AuthenticateEmail;
import com.tutornet.identity.application.port.in.RegisterEmail;
import com.tutornet.identity.application.port.out.LocalAccountRegistration;
import com.tutornet.identity.application.usecase.AuthenticationRejectedException;
import com.tutornet.identity.application.usecase.EmailAlreadyRegisteredException;
import com.tutornet.identity.authentication.application.PasswordService;
import com.tutornet.identity.identity.domain.IdentifierType;
import com.tutornet.identity.identity.domain.UserStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("persistence-test")
@EnabledIfEnvironmentVariable(named = "IDENTITY_TEST_DATABASE_URL", matches = ".+")
class RegistrationAndLoginIT {
    private static final String PASSWORD = "A strong passphrase 2026!";

    @Autowired
    private RegisterEmail registration;

    @Autowired
    private AuthenticateEmail login;

    @Autowired
    private LocalAccountRegistration registrationStore;

    @Autowired
    private PasswordService passwords;

    @Autowired
    private AccountIdentifierRepository identifiers;

    @Autowired
    private PasswordCredentialRepository credentials;

    @Autowired
    private UserRepository users;

    @Autowired
    private JdbcTemplate jdbc;

    private final List<RegisterEmail.Result> createdAccounts = new ArrayList<>();

    @AfterEach
    void deleteCreatedAccounts() {
        for (var created : createdAccounts) {
            jdbc.update("DELETE FROM password_credentials WHERE account_id = ?", created.accountId());
            jdbc.update("DELETE FROM account_identifiers WHERE account_id = ?", created.accountId());
            jdbc.update("DELETE FROM accounts WHERE id = ?", created.accountId());
            jdbc.update("DELETE FROM users WHERE id = ?", created.userId());
        }
    }

    @Test
    void registrationPersistsAllRecordsButRequiresVerifiedEmailBeforeLogin() {
        String email = uniqueEmail();
        var created = register("  " + email.toUpperCase(Locale.ROOT) + "  ", PASSWORD);
        assertThat(created.userId()).isNotNull();
        assertThat(created.accountId()).isNotNull();
        assertThat(credentials.findById(created.accountId())).isPresent();
        assertThat(credentials.findById(created.accountId()).orElseThrow().getPasswordHash())
                .isNotEqualTo(PASSWORD)
                .startsWith("$2");
        assertThatThrownBy(() -> login.authenticate(email, PASSWORD))
                .isInstanceOf(AuthenticationRejectedException.class);

        var identifier = identifiers
                .findByIdentifierTypeAndIdentifierNormalized(IdentifierType.EMAIL, email)
                .orElseThrow();
        assertThat(identifier.getVerifiedAt()).isNull();
        identifier.setVerifiedAt(Instant.now());
        identifiers.saveAndFlush(identifier);

        var loggedIn = login.authenticate(" " + email.toUpperCase(Locale.ROOT) + " ", PASSWORD);
        assertThat(loggedIn.userId()).isEqualTo(created.userId());
        assertThat(loggedIn.accountId()).isEqualTo(created.accountId());
        assertThatThrownBy(() -> login.authenticate(email, "wrong password"))
                .isInstanceOf(AuthenticationRejectedException.class);
    }

    @Test
    void duplicateRegistrationDoesNotLeavePartialUserOrAccount() {
        String email = uniqueEmail();
        register(email, PASSWORD);
        long usersBefore = users.count();
        assertThatThrownBy(() -> register(email.toUpperCase(Locale.ROOT), PASSWORD))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        assertThatThrownBy(
                        () -> registrationStore.register(email, passwords.encodeNewPassword(PASSWORD), Instant.now()))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        assertThat(users.count()).isEqualTo(usersBefore);
    }

    @Test
    void loginRejectsMissingEmailAndInactiveUsers() {
        String email = uniqueEmail();
        assertThatThrownBy(() -> login.authenticate(email, PASSWORD))
                .isInstanceOf(AuthenticationRejectedException.class);
        var created = register(email, PASSWORD);
        var identifier = identifiers
                .findByIdentifierTypeAndIdentifierNormalized(IdentifierType.EMAIL, email)
                .orElseThrow();
        identifier.setVerifiedAt(Instant.now());
        identifiers.saveAndFlush(identifier);
        var user = users.findById(created.userId()).orElseThrow();
        user.setStatus(UserStatus.DISABLED);
        user = users.saveAndFlush(user);
        assertThatThrownBy(() -> login.authenticate(email, PASSWORD))
                .isInstanceOf(AuthenticationRejectedException.class);
        user.setStatus(UserStatus.LOCKED);
        users.saveAndFlush(user);
        assertThatThrownBy(() -> login.authenticate(email, PASSWORD))
                .isInstanceOf(AuthenticationRejectedException.class);
    }

    private RegisterEmail.Result register(String email, String password) {
        var result = registration.register(email, password);
        createdAccounts.add(result);
        return result;
    }

    private static String uniqueEmail() {
        return "person-" + UUID.randomUUID() + "@example.com";
    }
}
