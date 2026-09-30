package com.tutornet.profile.platform.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.PartitionInfo;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.MessageListenerContainer;

class KafkaRecoveryTest {
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void dltFailureDoesNotRecoverTheRecord() {
        KafkaTemplate<Object, Object> template = mock(KafkaTemplate.class);
        ProducerFactory<Object, Object> factory = mock(ProducerFactory.class);
        when(template.getProducerFactory()).thenReturn(factory);
        when(factory.getConfigurationProperties()).thenReturn(Map.of("delivery.timeout.ms", 1000));
        when(template.partitionsFor("identity.user-events.v1.DLT"))
                .thenReturn(List.of(new PartitionInfo("identity.user-events.v1.DLT", 0, null, null, null)));
        when(template.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")));
        var handler = new KafkaErrorHandlingConfiguration().kafkaErrorHandler(template);
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        var record = new ConsumerRecord<>("identity.user-events.v1", 0, 0L, "key", "invalid");
        boolean recovered = handler.handleOne(
                new IllegalArgumentException("invalid"),
                record,
                mock(Consumer.class),
                mock(MessageListenerContainer.class));
        assertThat(recovered).isFalse();
        verify(template).send(any(ProducerRecord.class));
    }
}
