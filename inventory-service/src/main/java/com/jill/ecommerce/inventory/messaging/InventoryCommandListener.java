package com.jill.ecommerce.inventory.messaging;

import java.nio.charset.StandardCharsets;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;

import org.springframework.stereotype.Component;

import com.jill.ecommerce.inventory.reservation.ReservationService;

import tools.jackson.databind.json.JsonMapper;

@Component
public class InventoryCommandListener {

    static final String EVENT_TYPE_HEADER = "eventType";

    private static final Logger log = LoggerFactory.getLogger(InventoryCommandListener.class);

    private final ReservationService reservationService;
    private final JsonMapper jsonMapper;

    public InventoryCommandListener(ReservationService reservationService, JsonMapper jsonMapper) {
        this.reservationService = reservationService;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(topics = KafkaTopicConfig.INVENTORY_COMMANDS)
    public void onMessage(ConsumerRecord<String, String> record) {
        String eventType = eventType(record);
        log.info("Received {} for order {}", eventType, record.key());
        switch (eventType) {
            case "ConfirmReservation" -> {
                ConfirmReservation command = jsonMapper.readValue(record.value(), ConfirmReservation.class);
                reservationService.confirm(command.orderId());
            }
            case "ReleaseReservation" -> {
                ReleaseReservation command = jsonMapper.readValue(record.value(), ReleaseReservation.class);
                reservationService.release(command.orderId());
            }
            default -> throw new IllegalArgumentException("Unknown inventory command type: " + eventType);
        }

    }

    private static String eventType(ConsumerRecord<String, String> record) {
        Header header = record.headers().lastHeader(EVENT_TYPE_HEADER);
        if (header == null) {
            throw new IllegalArgumentException("Message for order " + record.key() + " has no eventType header");
        }
        return new String(header.value(), StandardCharsets.UTF_8);
    }

}
