package com.jill.ecommerce.payment.messaging;

import java.nio.charset.StandardCharsets;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.jill.ecommerce.payment.payment.PaymentService;

import tools.jackson.databind.json.JsonMapper;

@Component
public class PaymentCommandListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentCommandListener.class);

    private final PaymentService paymentService;
    private final JsonMapper jsonMapper;

    public PaymentCommandListener(PaymentService paymentService, JsonMapper jsonMapper) {
        this.paymentService = paymentService;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(topics = KafkaTopicConfig.PAYMENT_COMMANDS)
    public void onMessage(ConsumerRecord<String, String> record) {
        String eventType = eventType(record);
        log.info("Received {} for order {}", eventType, record.key());
        switch (eventType) {
            case "RequestPayment" ->
                paymentService.requestPayment(jsonMapper.readValue(record.value(), RequestPayment.class));
            case "RefundPayment" ->
                paymentService.refundPayment(jsonMapper.readValue(record.value(), RefundPayment.class));
            default -> throw new IllegalArgumentException("Unknown payment command type: " + eventType);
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
