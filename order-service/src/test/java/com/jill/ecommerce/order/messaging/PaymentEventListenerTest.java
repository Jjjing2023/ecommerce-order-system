package com.jill.ecommerce.order.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.jill.ecommerce.order.TestcontainersConfiguration;
import com.jill.ecommerce.order.inventory.InventoryClient;
import com.jill.ecommerce.order.inventory.ReservedItem;
import com.jill.ecommerce.order.order.OrderItemRequest;
import com.jill.ecommerce.order.order.OrderResponse;
import com.jill.ecommerce.order.order.OrderService;
import com.jill.ecommerce.order.order.OrderStatus;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
public class PaymentEventListenerTest {

    private static final UUID KEYBOARD = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired
    KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    ConsumerFactory<String, String> consumerFactory;

    @Autowired
    OrderService orderService;

    @MockitoBean
    InventoryClient inventoryClient;

    @Test
    void completesOrderWhenPaymentSucceededArrives() throws Exception {
        OrderResponse order = placePendingOrder();

        send(order.id(), "PaymentSucceeded", """
                {"orderId": "%s"}""".formatted(order.id()));

        assertThat(waitForFinalStatus(order)).isEqualTo(OrderStatus.COMPLETED);
    }

    @Test
    void cancelsOrderWhenPaymentFailedArrives() throws Exception {
        OrderResponse order = placePendingOrder();

        send(order.id(), "PaymentFailed", """
                {"orderId": "%s", "reason": "Declined by payment provider"}""".formatted(order.id()));

        assertThat(waitForFinalStatus(order)).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void movesUnknownEventToDeadLetterTopic() throws Exception {
        UUID orderId = UUID.randomUUID();

        send(orderId, "PaymentMaybe", "{}");

        assertThat(pollForKey("payment.events.DLT", orderId.toString()).value()).isEqualTo("{}");
    }

    @Test
    void movesEventWithoutTypeToDeadLetterTopic() throws Exception {
        UUID orderId = UUID.randomUUID();

        kafkaTemplate.send("payment.events", orderId.toString(), "{}").get();

        assertThat(pollForKey("payment.events.DLT", orderId.toString()).value()).isEqualTo("{}");
    }

    private OrderResponse placePendingOrder() {
        when(inventoryClient.reserve(any(), any()))
                .thenReturn(List.of(new ReservedItem(KEYBOARD, 1, new BigDecimal("49.99"))));
        return orderService.placeOrder(UUID.randomUUID(), "key-1", "tok_success",
                List.of(new OrderItemRequest(KEYBOARD, 1)));
    }

    private void send(UUID orderId, String eventType, String payload) throws Exception {
        ProducerRecord<String, String> record = new ProducerRecord<>("payment.events", orderId.toString(), payload);
        record.headers().add("eventType", eventType.getBytes(StandardCharsets.UTF_8));
        kafkaTemplate.send(record).get();
    }

    private OrderStatus waitForFinalStatus(OrderResponse order) {
        Instant deadline = Instant.now().plusSeconds(20);
        while (Instant.now().isBefore(deadline)) {
            OrderStatus status = orderService.getOrder(order.customerId(), order.id()).status();
            if (status != OrderStatus.PAYMENT_PENDING) {
                return status;
            }
            Thread.onSpinWait();
        }
        return OrderStatus.PAYMENT_PENDING;
    }

    private ConsumerRecord<String, String> pollForKey(String topic, String key) {
        Properties earliest = new Properties();
        earliest.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (Consumer<String, String> consumer = consumerFactory.createConsumer(
                "dlt-test-" + UUID.randomUUID(), null, null, earliest)) {
            consumer.subscribe(List.of(topic));
            Instant deadline = Instant.now().plusSeconds(30);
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

}
