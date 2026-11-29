package com.tutornet.socialcontent.platform.persistence.outbox;

public enum OutboxStatus {
    /** Awaiting first claim by a publisher worker. */
    PENDING,
    /** Currently claimed by a worker; a lease is held until {@code next_attempt_at}. */
    PROCESSING,
    /** Successfully delivered to Kafka. Terminal state. */
    PUBLISHED,
    /** Failed attempt; will be retried if {@code attempts < max_attempts}. */
    FAILED,
    /** Terminal poison state: exhausted all retry attempts; will never be retried. */
    DEAD
}
