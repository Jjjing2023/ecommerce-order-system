package com.jill.ecommerce.inventory.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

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

import com.jill.ecommerce.inventory.TestcontainersConfiguration;
import com.jill.ecommerce.inventory.product.Product;
import com.jill.ecommerce.inventory.product.ProductRepository;
import com.jill.ecommerce.inventory.reservation.ReservationRepository;
import com.jill.ecommerce.inventory.reservation.ReservationService;
import com.jill.ecommerce.inventory.reservation.ReservationStatus;
import com.jill.ecommerce.inventory.reservation.ReserveItemRequest;
import com.jill.ecommerce.inventory.reservation.ReserveRequest;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
public class InventoryCommandListenerTest {

    @Autowired
    KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    ConsumerFactory<String, String> consumerFactory;

    @Autowired
    ProductRepository productRepository;

    @Autowired
    ReservationService reservationService;

    @Autowired
    ReservationRepository reservationRepository;

    @Test
    void confirmsReservationWhenConfirmReservationArrives() throws Exception {
        Product keyboard = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        UUID orderId = reserve(keyboard, 3);

        send(orderId, "ConfirmReservation", """
                {"orderId": "%s"}""".formatted(orderId));

        assertThat(waitForFinalStatus(orderId)).isEqualTo(ReservationStatus.CONFIRMED);
        Product reloaded = productRepository.findById(keyboard.getId()).orElseThrow();
        assertThat(reloaded.getAvailableQty()).isEqualTo(7);
        assertThat(reloaded.getReservedQty()).isZero();
    }

    @Test
    void releasesReservationWhenReleaseReservationArrives() throws Exception {
        Product keyboard = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        UUID orderId = reserve(keyboard, 3);

        send(orderId, "ReleaseReservation", """
                {"orderId": "%s"}""".formatted(orderId));

        assertThat(waitForFinalStatus(orderId)).isEqualTo(ReservationStatus.RELEASED);
        Product reloaded = productRepository.findById(keyboard.getId()).orElseThrow();
        assertThat(reloaded.getAvailableQty()).isEqualTo(10);
        assertThat(reloaded.getReservedQty()).isZero();
    }

    @Test
    void movesUnknownCommandToDeadLetterTopic() throws Exception {
        UUID orderId = UUID.randomUUID();

        send(orderId, "ShipReservation", "{}");

        assertThat(pollForKey("inventory.commands.DLT", orderId.toString()).value()).isEqualTo("{}");
    }

    @Test
    void movesCommandWithoutTypeToDeadLetterTopic() throws Exception {
        UUID orderId = UUID.randomUUID();

        kafkaTemplate.send("inventory.commands", orderId.toString(), "{}").get();

        assertThat(pollForKey("inventory.commands.DLT", orderId.toString()).value()).isEqualTo("{}");
    }

    private UUID reserve(Product product, int qyt) {
        UUID orderId = UUID.randomUUID();
        reservationService.reserve(new ReserveRequest(orderId, List.of(new ReserveItemRequest(product.getId(), qyt))));
        return orderId;
    }

    private void send(UUID orderId, String eventType, String payload) throws InterruptedException, ExecutionException {
        ProducerRecord<String, String> record = new ProducerRecord<>("inventory.commands", orderId.toString(), payload);
        record.headers().add("eventType", eventType.getBytes(StandardCharsets.UTF_8));
        kafkaTemplate.send(record).get();
    }

    private ReservationStatus waitForFinalStatus(UUID orderId) {
        Instant deadline = Instant.now().plusSeconds(20);
        while (Instant.now().isBefore(deadline)) {
            ReservationStatus status = reservationRepository.findByOrderId(orderId).orElseThrow().getStatus();
            if (status != ReservationStatus.RESERVED) {
                return status;
            }
            Thread.onSpinWait();
        }
        return ReservationStatus.RESERVED;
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
