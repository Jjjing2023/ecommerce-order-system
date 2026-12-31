package com.jill.ecommerce.payment.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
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

import com.jill.ecommerce.payment.TestcontainersConfiguration;
import com.jill.ecommerce.payment.payment.Payment;
import com.jill.ecommerce.payment.payment.PaymentRepository;
import com.jill.ecommerce.payment.payment.PaymentStatus;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
public class PaymentCommandListenerTest {

    @Autowired
    KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    ConsumerFactory<String, String> consumerFactory;

    @Autowired
    PaymentRepository paymentRepository;

    @Test
    void chargesWhenRequestPaymentArrives() throws Exception {
        UUID orderId = UUID.randomUUID();
        String payload = """
                {"orderId": "%s", "amount": 49.99, "paymentToken": "tok_success"}""".formatted(orderId);

        send(orderId, "RequestPayment", payload);

        assertThat(waitForPayment(orderId)).hasValueSatisfying(
                payment -> assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED));
    }

    @Test
    void refundsWhenRefundPaymentArrives() throws Exception {
        UUID orderId = UUID.randomUUID();
        send(orderId, "RequestPayment", """
                {"orderId": "%s", "amount": 49.99, "paymentToken": "tok_success"}""".formatted(orderId));
        assertThat(waitForPayment(orderId)).isPresent();

        send(orderId, "RefundPayment", """
                {"orderId": "%s"}""".formatted(orderId));

        assertThat(waitForStatus(orderId, PaymentStatus.REFUNDED)).isTrue();
    }

    @Test
    void movesUnknownCommandToDeadLetterTopic() throws Exception {
        UUID orderId = UUID.randomUUID();

        send(orderId, "ChargeTwice", "{}");

        ConsumerRecord<String, String> dead = pollForKey("payment.commands.DLT", orderId.toString());
        assertThat(dead.value()).isEqualTo("{}");
    }

    @Test
    void movesCommandWithoutTypeToDeadLetterTopic() throws Exception {
        UUID orderId = UUID.randomUUID();

        kafkaTemplate.send("payment.commands", orderId.toString(), "{}").get();

        assertThat(pollForKey("payment.commands.DLT", orderId.toString()).value()).isEqualTo("{}");
    }

    private void send(UUID orderId, String eventType, String payload) throws Exception {
        ProducerRecord<String, String> record = new ProducerRecord<>("payment.commands", orderId.toString(), payload);
        record.headers().add("eventType", eventType.getBytes(StandardCharsets.UTF_8));
        kafkaTemplate.send(record).get();
    }

    private Optional<Payment> waitForPayment(UUID orderId) {
        Instant deadline = Instant.now().plusSeconds(20);
        while (Instant.now().isBefore(deadline)) {
            Optional<Payment> payment = paymentRepository.findByOrderId(orderId)
                    .filter(p -> p.getStatus() != PaymentStatus.PENDING);
            if (payment.isPresent()) {
                return payment;
            }
            Thread.onSpinWait();
        }
        return Optional.empty();
    }

    private boolean waitForStatus(UUID orderId, PaymentStatus expected) {
        Instant deadline = Instant.now().plusSeconds(20);
        while (Instant.now().isBefore(deadline)) {
            if (paymentRepository.findByOrderId(orderId).map(Payment::getStatus).orElse(null) == expected) {
                return true;
            }
            Thread.onSpinWait();
        }
        return false;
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
