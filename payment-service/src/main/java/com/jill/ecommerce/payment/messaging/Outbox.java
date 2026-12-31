package com.jill.ecommerce.payment.messaging;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

@Component
public class Outbox {

    private final OutboxEventRepository repository;
    private final JsonMapper jsonMapper;

    public Outbox(OutboxEventRepository repository, JsonMapper jsonMapper) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void add(UUID orderId, String topic, Object message) {
        String eventType = message.getClass().getSimpleName();
        repository.save(new OutboxEvent(orderId, topic, eventType, jsonMapper.writeValueAsString(message)));
    }

}
