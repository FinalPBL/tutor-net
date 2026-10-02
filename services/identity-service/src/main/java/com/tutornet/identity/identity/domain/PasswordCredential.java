package com.tutornet.identity.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "password_credentials")
public class PasswordCredential {

    @Id
    @Column(name = "account_id")
    private UUID accountId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, updatable = false)
    private Account account;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "password_algorithm", nullable = false, length = 32)
    private PasswordAlgorithm passwordAlgorithm;

    @Column(name = "password_changed_at", nullable = false)
    private Instant passwordChangedAt;

    @Version
    @Column(name = "row_version", nullable = false)
    private Long rowVersion;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PasswordCredential() {}

    public static PasswordCredential create(
            Account account, EncodedPassword encodedPassword, Instant passwordChangedAt) {
        Objects.requireNonNull(account, "account");
        if (account.getProvider() != AccountProvider.LOCAL) {
            throw new IllegalArgumentException("Password credentials require a LOCAL account");
        }
        Objects.requireNonNull(encodedPassword, "encodedPassword");
        PasswordCredential credential = new PasswordCredential();
        credential.account = account;
        credential.passwordHash = encodedPassword.hash();
        credential.passwordAlgorithm = encodedPassword.algorithm();
        credential.passwordChangedAt = Objects.requireNonNull(passwordChangedAt, "passwordChangedAt");
        return credential;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public Account getAccount() {
        return account;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public PasswordAlgorithm getPasswordAlgorithm() {
        return passwordAlgorithm;
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public Long getRowVersion() {
        return rowVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
