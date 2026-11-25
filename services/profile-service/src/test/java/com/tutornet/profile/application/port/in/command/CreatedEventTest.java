package com.tutornet.profile.application.port.in.command;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CreatedEventTest {
    private final UUID userId = UUID.randomUUID();

    @Test
    void acceptsTheUserCreatedContract() {
        assertThatCode(() -> event(userId).validate(userId.toString())).doesNotThrowAnyException();
    }

    @Test
    void rejectsAUserIdKeyMismatch() {
        assertThatThrownBy(() -> event(userId).validate(UUID.randomUUID().toString()))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void rejectsWrongPayloadShapeBeforeProvisioning() {
        var invalid = new CreatedEvent(
                UUID.randomUUID(),
                "identity.user.created",
                1,
                "identity-service",
                null,
                Instant.now(),
                null,
                null,
                null);
        assertThatThrownBy(() -> invalid.validate(userId.toString())).isInstanceOf(InvalidEventException.class);
    }

    @Test
    void rejectsAProducerOtherThanIdentityService() {
        var invalid = new CreatedEvent(
                UUID.randomUUID(),
                "identity.user.created",
                1,
                "identity-local",
                null,
                Instant.now(),
                null,
                null,
                new CreatedEvent.Data(userId));
        assertThatThrownBy(() -> invalid.validate(userId.toString())).isInstanceOf(InvalidEventException.class);
    }

    private CreatedEvent event(UUID userId) {
        return new CreatedEvent(
                UUID.randomUUID(),
                "identity.user.created",
                1,
                "identity-service",
                null,
                Instant.now(),
                null,
                null,
                new CreatedEvent.Data(userId));
    }
}
