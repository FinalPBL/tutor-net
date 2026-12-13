package com.tutornet.messaging.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.messaging.adapter.in.web.dto.MessagingDto.MessageResponse;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class MessagingDtoContractTest {

    @Test
    void httpMessageResponseKeepsItsExistingFourFieldShape() {
        assertThat(Arrays.stream(MessageResponse.class.getRecordComponents())
                        .map(java.lang.reflect.RecordComponent::getName)
                        .toList())
                .containsExactly("messageId", "conversationId", "senderUserId", "sentAt");
    }
}
