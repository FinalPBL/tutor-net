package com.tutornet.socialgraph.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class SocialPairTest {
    @Test
    void normalizesUuidOrderUsingDatabaseCompatibleTextOrdering() {
        UUID high = UUID.fromString("f0000000-0000-0000-0000-000000000001");
        UUID low = UUID.fromString("10000000-0000-0000-0000-000000000001");

        var pair = SocialPair.between(high, low);

        assertThat(pair.userAId()).isEqualTo(low);
        assertThat(pair.userBId()).isEqualTo(high);
        assertThat(pair.lockKey()).isEqualTo(low + ":" + high);
    }

    @Test
    void rejectsIdenticalUsers() {
        UUID user = UUID.randomUUID();

        assertThatThrownBy(() -> SocialPair.between(user, user)).isInstanceOf(SelfFollowException.class);
    }
}
