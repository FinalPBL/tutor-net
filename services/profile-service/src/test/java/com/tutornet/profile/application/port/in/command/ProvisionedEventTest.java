package com.tutornet.profile.application.port.in.command;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProvisionedEventTest {
    private final UUID userId = UUID.randomUUID();

    @Test
    void acceptsTheLegacyContractWithAnyNonblankProducer() {
        assertThatCode(() -> event("identity-local").validate(userId.toString()))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsMissingOrBlankLegacyProducer() {
        assertThatThrownBy(() -> event(null).validate(userId.toString())).isInstanceOf(InvalidEventException.class);
        assertThatThrownBy(() -> event(" ").validate(userId.toString())).isInstanceOf(InvalidEventException.class);
    }

    private ProvisionedEvent event(String producer) {
        return new ProvisionedEvent(
                UUID.randomUUID(),
                "identity.user.provisioned",
                1,
                producer,
                null,
                Instant.now(),
                null,
                null,
                new ProvisionedEvent.Data(userId, "Full Name"));
    }
}
