package com.tutornet.identity.adapter.out.messaging;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdentityUserCreatedPayloadTest {
    @Test
    void acceptsUserIdOnly() {
        var payload = new IdentityUserCreatedPayload(UUID.randomUUID());

        org.assertj.core.api.Assertions.assertThat(payload.userId()).isNotNull();
    }

    @Test
    void rejectsMissingUserId() {
        assertThatIllegalArgumentException().isThrownBy(() -> new IdentityUserCreatedPayload(null));
    }
}
