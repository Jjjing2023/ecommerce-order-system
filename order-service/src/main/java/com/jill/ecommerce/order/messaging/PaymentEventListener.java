package com.jill.ecommerce.order.messaging;

import java.nio.charset.StandardCharsets;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.jill.ecommerce.order.order.OrderService;

import tools.jackson.databind.json.JsonMapper;

@Component
public class PaymentEventListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventListener.class);

    private final OrderService orderService;
    private final JsonMapper jsonMapper;

    public PaymentEventListener(OrderService orderService, JsonMapper jsonMapper) {
        this.orderService = orderService;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(topics = KafkaTopicConfig.PAYMENT_EVENTS)
    public void onMessage(ConsumerRecord<String, String> record) {
        String eventType = eventType(record);
        log.info("Received {} for order {}", eventType, record.key());
        switch (eventType) {
            case "PaymentSucceeded" -> {
                PaymentSucceeded event = jsonMapper.readValue(record.value(), PaymentSucceeded.class);
                orderService.completePayment(event.orderId());
            }
            case "PaymentFailed" -> {
                PaymentFailed event = jsonMapper.readValue(record.value(), PaymentFailed.class);
                orderService.failPayment(event.orderId(), event.reason());
            }
            default -> throw new IllegalArgumentException("Unknown payment event type: " + eventType);
        }
    }

    private static String eventType(ConsumerRecord<String, String> record) {
        Header header = record.headers().lastHeader(OutboxPublisher.EVENT_TYPE_HEADER);
        if (header == null) {
            throw new IllegalArgumentException("Message for order " + record.key() + " has no eventType header");
        }
        return new String(header.value(), StandardCharsets.UTF_8);
    }

}
