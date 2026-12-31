package com.jill.ecommerce.payment.messaging;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "outbox_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID orderId;

    private String topic;

    private String eventType;

    private String payload;

    @CreationTimestamp
    private Instant createdAt;

    private Instant publishedAt;

    public OutboxEvent(UUID orderId, String topic, String eventType, String payload) {
        this.orderId = orderId;
        this.topic = topic;
        this.eventType = eventType;
        this.payload = payload;
    }

    public void markPublished(Instant publishedAt) {
        this.publishedAt = publishedAt;
    }

}
