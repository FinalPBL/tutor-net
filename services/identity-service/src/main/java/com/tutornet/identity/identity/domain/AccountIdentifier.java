package com.tutornet.identity.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(
        name = "account_identifiers",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uq_account_identifiers_type_normalized",
                        columnNames = {"identifier_type", "identifier_normalized"}))
public class AccountIdentifier {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, updatable = false)
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(name = "identifier_type", nullable = false, length = 32)
    private IdentifierType identifierType;

    @Column(name = "identifier_value", nullable = false, length = 320)
    private String identifierValue;

    @Column(name = "identifier_normalized", nullable = false, length = 320)
    private String identifierNormalized;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AccountIdentifier() {}

    public AccountIdentifier(
            Account account, IdentifierType identifierType, String identifierValue, String identifierNormalized) {
        if (identifierType == IdentifierType.EMAIL) {
            throw new IllegalArgumentException("Use AccountIdentifier.email(account, rawEmail)");
        }
        this.account = Objects.requireNonNull(account, "account");
        this.identifierType = Objects.requireNonNull(identifierType, "identifierType");
        this.identifierValue = Objects.requireNonNull(identifierValue, "identifierValue");
        this.identifierNormalized = Objects.requireNonNull(identifierNormalized, "identifierNormalized");
    }

    public static AccountIdentifier email(Account account, String rawEmail) {
        Objects.requireNonNull(account, "account");
        EmailIdentifierNormalizer.Result email = EmailIdentifierNormalizer.normalize(rawEmail);
        AccountIdentifier identifier = new AccountIdentifier();
        identifier.account = account;
        identifier.identifierType = IdentifierType.EMAIL;
        identifier.identifierValue = email.value();
        identifier.identifierNormalized = email.normalized();
        return identifier;
    }

    public UUID getId() {
        return id;
    }

    public Account getAccount() {
        return account;
    }

    public IdentifierType getIdentifierType() {
        return identifierType;
    }

    public String getIdentifierValue() {
        return identifierValue;
    }

    public String getIdentifierNormalized() {
        return identifierNormalized;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public void setVerifiedAt(Instant verifiedAt) {
        this.verifiedAt = verifiedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
