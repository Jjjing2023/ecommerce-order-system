package com.jill.ecommerce.payment.messaging;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    public static final String EVENT_TYPE_HEADER = "eventType";

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxPublisher(OutboxEventRepository repository, KafkaTemplate<String, String> kafkaTemplate) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelayString = "${outbox.poll-interval}")
    public void publishPending() {
        for (OutboxEvent event : repository.findTop100ByPublishedAtIsNullOrderByCreatedAtAsc()) {
            ProducerRecord<String, String> record = new ProducerRecord<>(
                    event.getTopic(), event.getOrderId().toString(), event.getPayload());
            record.headers().add(EVENT_TYPE_HEADER, event.getEventType().getBytes(StandardCharsets.UTF_8));
            try {
                kafkaTemplate.send(record).orTimeout(10, TimeUnit.SECONDS).join();
            } catch (RuntimeException e) {
                log.warn("Outbox event {} for order {} not published; will retry", event.getId(), event.getOrderId(),
                        e);
                return;
            }
            event.markPublished(Instant.now());
            repository.save(event);
            log.info("Published {} for order {} to {}", event.getEventType(), event.getOrderId(), event.getTopic());
        }
    }

}
