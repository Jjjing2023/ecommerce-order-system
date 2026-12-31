package com.jill.ecommerce.payment.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.ConsumerFactory;

import com.jill.ecommerce.payment.TestcontainersConfiguration;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OutboxPublisherTest {

    @Autowired
    OutboxEventRepository repository;

    @Autowired
    ConsumerFactory<String, String> consumerFactory;

    @Test
    void publishesPendingEventWithOrderIdAsKeyAndMarksItPublished() {
        UUID orderId = UUID.randomUUID();
        OutboxEvent saved = repository.save(new OutboxEvent(
                orderId, KafkaTopicConfig.PAYMENT_EVENTS, "PaymentSucceeded", "{\"amount\":10.00}"));

        ConsumerRecord<String, String> record = pollForKey(KafkaTopicConfig.PAYMENT_EVENTS, orderId.toString());

        assertThat(record.value()).isEqualTo("{\"amount\":10.00}");
        assertThat(new String(record.headers().lastHeader("eventType").value(), StandardCharsets.UTF_8))
                .isEqualTo("PaymentSucceeded");
        assertThat(waitUntilPublished(saved.getId())).isNotNull();
    }

    private ConsumerRecord<String, String> pollForKey(String topic, String key) {
        Properties earliest = new Properties();
        earliest.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (Consumer<String, String> consumer = consumerFactory.createConsumer(
                "outbox-test-" + UUID.randomUUID(), null, null, earliest)) {
            consumer.subscribe(List.of(topic));
            Instant deadline = Instant.now().plusSeconds(20);
            while (Instant.now().isBefore(deadline)) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
                    if (key.equals(record.key())) {
                        return record;
                    }
                }
            }
        }
        throw new AssertionError("No record with key " + key + " on " + topic);
    }

    private Instant waitUntilPublished(UUID eventId) {
        Instant deadline = Instant.now().plusSeconds(10);
        while (Instant.now().isBefore(deadline)) {
            Instant publishedAt = repository.findById(eventId).orElseThrow().getPublishedAt();
            if (publishedAt != null) {
                return publishedAt;
            }
            Thread.onSpinWait();
        }
        return null;
    }

}
