package com.jill.ecommerce.payment.messaging;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;

class OutboxPublisherFailureTest {

    @Test
    @SuppressWarnings("unchecked")
    void keepsEventsPendingAndStopsWhenKafkaIsDown() {
        OutboxEventRepository repository = mock(OutboxEventRepository.class);
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        OutboxEvent first = new OutboxEvent(UUID.randomUUID(), "payment.events", "PaymentSucceeded", "{}");
        OutboxEvent second = new OutboxEvent(UUID.randomUUID(), "payment.events", "PaymentSucceeded", "{}");
        when(repository.findTop100ByPublishedAtIsNullOrderByCreatedAtAsc()).thenReturn(List.of(first, second));
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.failedFuture(new KafkaException("broker down")));

        new OutboxPublisher(repository, kafkaTemplate).publishPending();

        verify(kafkaTemplate, times(1)).send(any(ProducerRecord.class));
        verify(repository, never()).save(any());
    }

}
