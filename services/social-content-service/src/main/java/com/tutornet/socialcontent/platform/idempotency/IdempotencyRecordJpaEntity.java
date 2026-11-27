package com.tutornet.socialcontent.platform.idempotency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_idempotency_record")
public class IdempotencyRecordJpaEntity {
    @Id
    private UUID id;

    @Column(name = "operation_scope", nullable = false, length = 160)
    private String operationScope;

    @Column(name = "caller_scope", nullable = false, length = 160)
    private String callerScope;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String key;

    @Column(nullable = false, length = 128)
    private String requestFingerprint;

    @Column(nullable = false, length = 24)
    private String state;

    private Integer responseStatus;

    @Column(name = "response_content_type", length = 255)
    private String responseContentType;

    @Column(columnDefinition = "text")
    private String responseBody;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant expiresAt;

    protected IdempotencyRecordJpaEntity() {}

    public IdempotencyRecordJpaEntity(
            UUID id,
            String operationScope,
            String callerScope,
            String key,
            String fingerprint,
            Instant createdAt,
            Instant expiresAt) {
        this.id = id;
        this.operationScope = operationScope;
        this.callerScope = callerScope;
        this.key = key;
        this.requestFingerprint = fingerprint;
        this.state = "IN_PROGRESS";
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public UUID getId() {
        return id;
    }

    public String getOperationScope() {
        return operationScope;
    }

    public String getCallerScope() {
        return callerScope;
    }

    public String getKey() {
        return key;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public void setRequestFingerprint(String requestFingerprint) {
        this.requestFingerprint = requestFingerprint;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public Integer getResponseStatus() {
        return responseStatus;
    }

    public void setResponseStatus(Integer responseStatus) {
        this.responseStatus = responseStatus;
    }

    public String getResponseContentType() {
        return responseContentType;
    }

    public void setResponseContentType(String responseContentType) {
        this.responseContentType = responseContentType;
    }

    public String getResponseBody() {
        return responseBody;
    }

    public void setResponseBody(String responseBody) {
        this.responseBody = responseBody;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }
}
