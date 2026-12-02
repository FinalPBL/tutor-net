package com.tutornet.messaging.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConversationTest {

    private final UUID low = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private final UUID high = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void sameParticipantsInEitherOrderGiveTheSamePair() {
        var fromLow = Conversation.between(UUID.randomUUID(), low, high, Instant.EPOCH);
        var fromHigh = Conversation.between(UUID.randomUUID(), high, low, Instant.EPOCH);

        assertThat(fromHigh.participantA()).isEqualTo(fromLow.participantA()).isEqualTo(low);
        assertThat(fromHigh.participantB()).isEqualTo(fromLow.participantB()).isEqualTo(high);
        assertThat(fromHigh.peerOf(high)).isEqualTo(low);
    }

    @Test
    void ordersLikePostgresNotLikeUuidCompareTo() {
        UUID signedNegative = UUID.fromString("80000000-0000-0000-0000-000000000000");
        var c = Conversation.between(UUID.randomUUID(), signedNegative, low, Instant.EPOCH);
        assertThat(c.participantA()).isEqualTo(low);
    }

    @Test
    void cannotTalkToYourself() {
        assertThatThrownBy(() -> Conversation.between(UUID.randomUUID(), low, low, Instant.EPOCH))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void onlyTheTwoMembersBelongToTheConversation() {
        var c = Conversation.between(UUID.randomUUID(), low, high, Instant.EPOCH);
        c.requireMember(low);
        c.requireMember(high);
        assertThatThrownBy(() -> c.requireMember(UUID.randomUUID()))
                .isInstanceOf(DomainException.class)
                .extracting("code")
                .isEqualTo("FORBIDDEN");
    }

    @Test
    void aMessageNeedsAnIdAndNonBlankTextUpToTheLimit() {
        UUID conversation = UUID.randomUUID();
        String max = "x".repeat(ChatMessage.TEXT_MAX);
        assertThat(new ChatMessage(UUID.randomUUID(), conversation, low, max, Instant.EPOCH).text())
                .hasSize(ChatMessage.TEXT_MAX);

        assertThatThrownBy(() -> new ChatMessage(UUID.randomUUID(), conversation, low, max + "x", Instant.EPOCH))
                .extracting("field")
                .isEqualTo("text");
        assertThatThrownBy(() -> new ChatMessage(UUID.randomUUID(), conversation, low, "  ", Instant.EPOCH))
                .extracting("field")
                .isEqualTo("text");
        assertThatThrownBy(() -> new ChatMessage(null, conversation, low, "hi", Instant.EPOCH))
                .extracting("field")
                .isEqualTo("messageId");
    }
}
