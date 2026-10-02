package com.tutornet.identity.identity.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.identity.adapter.out.persistence.identity.AccountIdentifierPersistenceAdapter;
import com.tutornet.identity.adapter.out.persistence.identity.AccountIdentifierRepository;
import com.tutornet.identity.adapter.out.persistence.identity.AccountRepository;
import com.tutornet.identity.adapter.out.persistence.identity.PasswordCredentialRepository;
import com.tutornet.identity.adapter.out.persistence.identity.UserRepository;
import com.tutornet.identity.adapter.out.security.BCryptPasswordHasher;
import com.tutornet.identity.application.port.in.FindEmailIdentifier;
import com.tutornet.identity.authentication.application.PasswordService;
import com.tutornet.identity.identity.domain.Account;
import com.tutornet.identity.identity.domain.AccountIdentifier;
import com.tutornet.identity.identity.domain.AccountProvider;
import com.tutornet.identity.identity.domain.EncodedPassword;
import com.tutornet.identity.identity.domain.IdentifierType;
import com.tutornet.identity.identity.domain.PasswordAlgorithm;
import com.tutornet.identity.identity.domain.PasswordCredential;
import com.tutornet.identity.identity.domain.User;
import com.tutornet.identity.identity.domain.UserStatus;
import com.tutornet.identity.infrastructure.config.EmailIdentifierLookupConfiguration;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(showSql = false)
@Import({
    AccountIdentifierPersistenceAdapter.class,
    EmailIdentifierLookupConfiguration.class,
    com.tutornet.identity.platform.configuration.CapabilityJpaConfiguration.class
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("persistence-test")
@EnabledIfEnvironmentVariable(named = "IDENTITY_TEST_DATABASE_URL", matches = ".+")
class IdentityPersistenceTests {

    private static final Instant PASSWORD_CHANGED_AT = Instant.parse("2026-09-09T03:00:00Z");
    private static final EncodedPassword ENCODED_PASSWORD = new PasswordService(
                    new BCryptPasswordHasher(), Clock.fixed(PASSWORD_CHANGED_AT, ZoneOffset.UTC))
            .encodeNewPassword("persistence test passphrase");

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AccountIdentifierRepository identifierRepository;

    @Autowired
    private PasswordCredentialRepository credentialRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private FindEmailIdentifier emailLookup;

    @ParameterizedTest
    @EnumSource(UserStatus.class)
    void persistUserWithStringStatusAndGeneratedMetadata(UserStatus status) {
        User user = userRepository.saveAndFlush(new User(status));
        UUID userId = user.getId();
        entityManager.clear();

        User restoredUser = userRepository.findById(userId).orElseThrow();
        assertThat(restoredUser.getStatus()).isEqualTo(status);
        assertThat(restoredUser.getAuthVersion()).isEqualTo(1);
        assertThat(restoredUser.getRowVersion()).isZero();
        assertThat(restoredUser.getCreatedAt()).isNotNull();
        assertThat(restoredUser.getUpdatedAt()).isNotNull();
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM users WHERE id = ?", String.class, userId))
                .isEqualTo(status.name());
    }

    @Test
    void loadAccountsAndIdentifiersByParent() {
        User user = userRepository.saveAndFlush(new User(UserStatus.ACTIVE));
        Account localAccount = accountRepository.saveAndFlush(new Account(user, AccountProvider.LOCAL, null));
        Account googleAccount =
                accountRepository.saveAndFlush(new Account(user, AccountProvider.GOOGLE, "google-subject"));
        AccountIdentifier email =
                identifierRepository.saveAndFlush(AccountIdentifier.email(localAccount, "  Learner@Example.com  "));
        identifierRepository.saveAndFlush(
                new AccountIdentifier(localAccount, IdentifierType.USERNAME, "Learner", "learner"));
        entityManager.clear();

        assertThat(accountRepository.findAllByUser_Id(user.getId()))
                .extracting(Account::getId)
                .containsExactlyInAnyOrder(localAccount.getId(), googleAccount.getId());
        Account restoredAccount =
                accountRepository.findById(localAccount.getId()).orElseThrow();
        assertThat(restoredAccount.getUser().getId()).isEqualTo(user.getId());
        assertThat(identifierRepository.findAllByAccount_Id(localAccount.getId()))
                .hasSize(2);
        assertThat(credentialRepository.findById(localAccount.getId())).isEmpty();
        assertThat(restoredAccount.getRowVersion()).isZero();
        assertThat(restoredAccount.getCreatedAt()).isNotNull();
        assertThat(restoredAccount.getUpdatedAt()).isNotNull();
        AccountIdentifier restoredEmail =
                emailLookup.findByEmail("  LEARNER@Example.com  ").orElseThrow();
        assertThat(restoredEmail.getId()).isEqualTo(email.getId());
        assertThat(restoredEmail.getIdentifierValue()).isEqualTo("Learner@Example.com");
        assertThat(restoredEmail.getAccount().getId()).isEqualTo(localAccount.getId());
        assertThat(restoredEmail.getVerifiedAt()).isNull();
        assertThat(restoredEmail.getCreatedAt()).isNotNull();
    }

    @Test
    void emailLookupDoesNotMatchAnotherIdentifierType() {
        Account account = persistLocalAccount();
        identifierRepository.saveAndFlush(
                new AccountIdentifier(account, IdentifierType.USERNAME, "u@example.com", "u@example.com"));
        entityManager.clear();

        assertThat(emailLookup.findByEmail("U@example.com")).isEmpty();
    }

    @Test
    void persistPasswordCredentialUsingAccountIdAsPrimaryKey() {
        Account account = persistLocalAccount();
        Instant passwordChangedAt = Instant.parse("2026-09-09T03:00:00Z");
        PasswordCredential credential = credentialRepository.saveAndFlush(
                PasswordCredential.create(account, ENCODED_PASSWORD, passwordChangedAt));
        assertThat(credential.getAccountId()).isEqualTo(account.getId());
        entityManager.clear();

        PasswordCredential restoredCredential =
                credentialRepository.findById(account.getId()).orElseThrow();
        assertThat(restoredCredential.getAccount().getId()).isEqualTo(account.getId());
        assertThat(restoredCredential.getPasswordAlgorithm()).isEqualTo(PasswordAlgorithm.BCRYPT);
        assertThat(restoredCredential.getPasswordHash()).isEqualTo(ENCODED_PASSWORD.hash());
        assertThat(restoredCredential.getPasswordChangedAt()).isEqualTo(passwordChangedAt);
        assertThat(restoredCredential.getRowVersion()).isZero();
        assertThat(restoredCredential.getCreatedAt()).isNotNull();
        assertThat(restoredCredential.getUpdatedAt()).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT password_algorithm FROM password_credentials WHERE account_id = ?",
                        String.class,
                        account.getId()))
                .isEqualTo("BCRYPT");
    }

    @Test
    void loadAccountWithoutFetchingCredential() {
        Account account = persistLocalAccount();
        credentialRepository.saveAndFlush(PasswordCredential.create(account, ENCODED_PASSWORD, PASSWORD_CHANGED_AT));
        entityManager.clear();
        Statistics statistics = entityManager
                .getEntityManager()
                .getEntityManagerFactory()
                .unwrap(SessionFactory.class)
                .getStatistics();
        boolean isStatisticsEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        try {
            assertThat(accountRepository.findById(account.getId())).isPresent();
            assertThat(statistics
                            .getEntityStatistics(PasswordCredential.class.getName())
                            .getLoadCount())
                    .isZero();
        } finally {
            statistics.setStatisticsEnabled(isStatisticsEnabled);
        }
    }

    @Test
    void rejectDuplicateNormalizedIdentifierAcrossAccounts() {
        Account firstAccount = persistLocalAccount();
        Account secondAccount = persistLocalAccount();
        identifierRepository.saveAndFlush(AccountIdentifier.email(firstAccount, "Learner@Example.com"));

        assertThatThrownBy(() -> identifierRepository.saveAndFlush(
                        AccountIdentifier.email(secondAccount, "  LEARNER@example.com  ")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("uq_account_identifiers_type_normalized");
    }

    @Test
    void allowSameNormalizedValueForDifferentIdentifierTypes() {
        Account account = persistLocalAccount();
        identifierRepository.saveAndFlush(
                new AccountIdentifier(account, IdentifierType.PHONE, "+84901234567", "+84901234567"));
        identifierRepository.saveAndFlush(
                new AccountIdentifier(account, IdentifierType.USERNAME, "+84901234567", "+84901234567"));
        entityManager.clear();

        assertThat(identifierRepository.findAllByAccount_Id(account.getId())).hasSize(2);
    }

    @Test
    void allowMultipleLocalAccountsWithNullProviderSubject() {
        Account firstAccount = persistLocalAccount();
        Account secondAccount = persistLocalAccount();
        entityManager.clear();

        assertThat(firstAccount.getId()).isNotEqualTo(secondAccount.getId());
        assertThat(accountRepository
                        .findById(firstAccount.getId())
                        .orElseThrow()
                        .getProviderSubject())
                .isNull();
        assertThat(accountRepository
                        .findById(secondAccount.getId())
                        .orElseThrow()
                        .getProviderSubject())
                .isNull();
    }

    @Test
    void rejectDuplicateExternalProviderSubject() {
        User firstUser = userRepository.saveAndFlush(new User(UserStatus.ACTIVE));
        User secondUser = userRepository.saveAndFlush(new User(UserStatus.ACTIVE));
        accountRepository.saveAndFlush(new Account(firstUser, AccountProvider.GOOGLE, "external-subject"));

        assertThatThrownBy(() -> accountRepository.saveAndFlush(
                        new Account(secondUser, AccountProvider.GOOGLE, "external-subject")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("uq_accounts_provider_subject");
    }

    @Test
    void allowSameSubjectForDifferentExternalProviders() {
        User user = userRepository.saveAndFlush(new User(UserStatus.ACTIVE));
        Account googleAccount =
                accountRepository.saveAndFlush(new Account(user, AccountProvider.GOOGLE, "external-subject"));
        Account appleAccount =
                accountRepository.saveAndFlush(new Account(user, AccountProvider.APPLE, "external-subject"));

        assertThat(googleAccount.getId()).isNotEqualTo(appleAccount.getId());
    }

    @Test
    void rejectStaleUserUpdateAndAdvanceVersionAutomatically() {
        User staleUser = userRepository.saveAndFlush(new User(UserStatus.ACTIVE));
        Instant createdAt = staleUser.getCreatedAt();
        entityManager.clear();

        User currentUser = userRepository.findById(staleUser.getId()).orElseThrow();
        currentUser.setStatus(UserStatus.LOCKED);
        userRepository.flush();
        assertThat(currentUser.getRowVersion()).isEqualTo(1L);
        assertThat(currentUser.getUpdatedAt()).isAfterOrEqualTo(createdAt);
        assertThat(currentUser.getCreatedAt()).isEqualTo(createdAt);
        entityManager.clear();

        staleUser.setStatus(UserStatus.DISABLED);
        assertThatThrownBy(() -> userRepository.saveAndFlush(staleUser))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    void rejectDeletingUserThatStillHasAnAccount() {
        Account account = persistLocalAccount();

        assertThatThrownBy(() -> jdbcTemplate.update(
                        "DELETE FROM users WHERE id = ?", account.getUser().getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("fk_accounts_user");
    }

    @Test
    void rejectDeletingAccountThatStillHasAnIdentifier() {
        Account account = persistLocalAccount();
        identifierRepository.saveAndFlush(
                new AccountIdentifier(account, IdentifierType.USERNAME, "Learner", "learner"));

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM accounts WHERE id = ?", account.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("fk_account_identifiers_account");
    }

    @Test
    void rejectDeletingAccountThatStillHasAPasswordCredential() {
        Account account = persistLocalAccount();
        credentialRepository.saveAndFlush(PasswordCredential.create(account, ENCODED_PASSWORD, PASSWORD_CHANGED_AT));

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM accounts WHERE id = ?", account.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("fk_password_credentials_account");
    }

    @Test
    void preserveVerifiedInstantAcrossDatabaseTimeZones() {
        AccountIdentifier identifier = AccountIdentifier.email(persistLocalAccount(), "Learner@Example.com");
        Instant verifiedAt = Instant.parse("2026-09-09T03:00:00.123456Z");
        identifier.setVerifiedAt(verifiedAt);
        identifierRepository.saveAndFlush(identifier);
        entityManager.clear();
        jdbcTemplate.execute("SET LOCAL TIME ZONE 'Asia/Ho_Chi_Minh'");

        assertThat(identifierRepository
                        .findById(identifier.getId())
                        .orElseThrow()
                        .getVerifiedAt())
                .isEqualTo(verifiedAt);
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT pg_typeof(verified_at)::text FROM account_identifiers WHERE id = ?",
                        String.class,
                        identifier.getId()))
                .isEqualTo("timestamp with time zone");
    }

    private Account persistLocalAccount() {
        User user = userRepository.saveAndFlush(new User(UserStatus.ACTIVE));
        return accountRepository.saveAndFlush(new Account(user, AccountProvider.LOCAL, null));
    }
}
