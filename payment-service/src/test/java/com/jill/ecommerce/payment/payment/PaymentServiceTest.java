package com.jill.ecommerce.payment.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.jill.ecommerce.payment.TestcontainersConfiguration;
import com.jill.ecommerce.payment.gateway.ChargeStatus;
import com.jill.ecommerce.payment.gateway.PaymentGateway;
import com.jill.ecommerce.payment.messaging.OutboxEvent;
import com.jill.ecommerce.payment.messaging.OutboxEventRepository;
import com.jill.ecommerce.payment.messaging.RefundPayment;
import com.jill.ecommerce.payment.messaging.RequestPayment;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PaymentServiceTest {
    private static final BigDecimal AMOUNT = new BigDecimal("119.97");

    @Autowired
    PaymentService paymentService;

    @Autowired
    PaymentRepository paymentRepository;

    @Autowired
    OutboxEventRepository outboxEventRepository;

    @Autowired
    PaymentGateway gateway;

    @Test
    void recordsSuccessAndPublishesPaymentSucceeded() {
        UUID orderId = UUID.randomUUID();

        paymentService.requestPayment(new RequestPayment(orderId, AMOUNT, "tok_success"));

        Payment payment = paymentRepository.findByOrderId(orderId).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(payment.getAmount()).isEqualByComparingTo(AMOUNT);
        assertThat(outboxEventRepository.findByOrderId(orderId)).singleElement().satisfies(event -> {
            assertThat(event.getTopic()).isEqualTo("payment.events");
            assertThat(event.getEventType()).isEqualTo("PaymentSucceeded");
        });
    }

    @Test
    void recordsDeclineAndPublishesPaymentFailed() {
        UUID orderId = UUID.randomUUID();

        paymentService.requestPayment(new RequestPayment(orderId, AMOUNT, "tok_decline"));

        Payment payment = paymentRepository.findByOrderId(orderId).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.getFailureReason()).isEqualTo("Declined by payment provider");
        assertThat(outboxEventRepository.findByOrderId(orderId)).singleElement()
                .extracting(OutboxEvent::getEventType).isEqualTo("PaymentFailed");
    }

    @Test
    void marksUnknownWithoutEventWhenResponseIsLost() {
        UUID orderId = UUID.randomUUID();

        paymentService.requestPayment(new RequestPayment(orderId, AMOUNT, "tok_timeout"));

        assertThat(paymentRepository.findByOrderId(orderId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(outboxEventRepository.findByOrderId(orderId)).isEmpty();
    }

    @Test
    void marksUnknownWithoutEventWhenResultIsDelayed() {
        UUID orderId = UUID.randomUUID();

        paymentService.requestPayment(new RequestPayment(orderId, AMOUNT, "tok_delayed"));

        assertThat(paymentRepository.findByOrderId(orderId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(outboxEventRepository.findByOrderId(orderId)).isEmpty();
    }

    @Test
    void ignoresDuplicateRequestAfterFinalResult() {
        UUID orderId = UUID.randomUUID();
        RequestPayment command = new RequestPayment(orderId, AMOUNT, "tok_success");

        paymentService.requestPayment(command);
        paymentService.requestPayment(command);

        assertThat(paymentRepository.findByOrderId(orderId)).isPresent();
        assertThat(outboxEventRepository.findByOrderId(orderId)).hasSize(1);
    }

    @Test
    void retryOfInterruptedPaymentDoesNotChargeTwice() {
        UUID orderId = UUID.randomUUID();
        gateway.charge(orderId.toString(), AMOUNT, "tok_success");
        paymentRepository.saveAndFlush(new Payment(orderId, AMOUNT, "tok_success"));

        paymentService.requestPayment(new RequestPayment(orderId, AMOUNT, "tok_decline"));

        assertThat(paymentRepository.findByOrderId(orderId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(gateway.query(orderId.toString())).contains(ChargeStatus.SUCCEEDED);
    }

    @Test
    void refundsSucceededPaymentOnlyOnce() {
        UUID orderId = UUID.randomUUID();
        paymentService.requestPayment(new RequestPayment(orderId, AMOUNT, "tok_success"));

        paymentService.refundPayment(new RefundPayment(orderId));
        paymentService.refundPayment(new RefundPayment(orderId));

        assertThat(paymentRepository.findByOrderId(orderId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.REFUNDED);
        assertThat(gateway.query(orderId.toString())).contains(ChargeStatus.REFUNDED);
    }

    @Test
    void ignoresRefundOfPaymentThatWasNotCharged() {
        UUID orderId = UUID.randomUUID();
        paymentService.requestPayment(new RequestPayment(orderId, AMOUNT, "tok_decline"));

        paymentService.refundPayment(new RefundPayment(orderId));
        paymentService.refundPayment(new RefundPayment(UUID.randomUUID()));

        assertThat(paymentRepository.findByOrderId(orderId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void reconcilesLostResponseToSuccess() {
        UUID orderId = UUID.randomUUID();
        paymentService.requestPayment(new RequestPayment(orderId, AMOUNT, "tok_timeout"));

        paymentService.reconcile(paymentRepository.findByOrderId(orderId).orElseThrow());

        assertThat(paymentRepository.findByOrderId(orderId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(outboxEventRepository.findByOrderId(orderId)).singleElement()
                .extracting(OutboxEvent::getEventType).isEqualTo("PaymentSucceeded");
    }

    @Test
    void reconcilesDelayedChargeToSuccess() {
        UUID orderId = UUID.randomUUID();
        paymentService.requestPayment(new RequestPayment(orderId, AMOUNT, "tok_delayed"));

        paymentService.reconcile(paymentRepository.findByOrderId(orderId).orElseThrow());

        assertThat(paymentRepository.findByOrderId(orderId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void reconcilesDeclinedChargeToFailure() {
        UUID orderId = UUID.randomUUID();
        gateway.charge(orderId.toString(), AMOUNT, "tok_decline");
        Payment unknown = unknownPayment(orderId);

        paymentService.reconcile(unknown);

        Payment payment = paymentRepository.findByOrderId(orderId).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.getFailureReason()).isEqualTo("Declined by payment provider");
        assertThat(outboxEventRepository.findByOrderId(orderId)).singleElement()
                .extracting(OutboxEvent::getEventType).isEqualTo("PaymentFailed");
    }

    @Test
    void reconcilesChargeUnknownToProviderToFailure() {
        UUID orderId = UUID.randomUUID();
        Payment unknown = unknownPayment(orderId);

        paymentService.reconcile(unknown);

        Payment payment = paymentRepository.findByOrderId(orderId).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.getFailureReason()).isEqualTo("Payment provider has no record of the charge");
    }

    @Test
    void leavesPaymentUnknownWhenProviderStatusIsUnexpected() {
        UUID orderId = UUID.randomUUID();
        gateway.charge(orderId.toString(), AMOUNT, "tok_success");
        gateway.refund(orderId.toString());
        Payment unknown = unknownPayment(orderId);

        paymentService.reconcile(unknown);

        assertThat(paymentRepository.findByOrderId(orderId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(outboxEventRepository.findByOrderId(orderId)).isEmpty();
    }

    private Payment unknownPayment(UUID orderId) {
        Payment payment = new Payment(orderId, AMOUNT, "tok_timeout");
        payment.markUnknown();
        return paymentRepository.saveAndFlush(payment);
    }

}
