package com.jill.ecommerce.payment.payment;

import java.util.Optional;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.jill.ecommerce.payment.gateway.ChargeStatus;
import com.jill.ecommerce.payment.gateway.GatewayTimeoutException;
import com.jill.ecommerce.payment.gateway.PaymentGateway;
import com.jill.ecommerce.payment.messaging.KafkaTopicConfig;
import com.jill.ecommerce.payment.messaging.Outbox;
import com.jill.ecommerce.payment.messaging.PaymentFailed;
import com.jill.ecommerce.payment.messaging.PaymentSucceeded;
import com.jill.ecommerce.payment.messaging.RefundPayment;
import com.jill.ecommerce.payment.messaging.RequestPayment;

@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final PaymentGateway gateway;
    private final Outbox outbox;
    private final TransactionTemplate transactionTemplate;

    public PaymentService(PaymentRepository paymentRepository, PaymentGateway gateway, Outbox outbox,
            TransactionTemplate transactionTemplate) {
        this.paymentRepository = paymentRepository;
        this.gateway = gateway;
        this.outbox = outbox;
        this.transactionTemplate = transactionTemplate;
    }

    public void requestPayment(RequestPayment command) {
        Payment payment = transactionTemplate.execute(status -> paymentRepository
                .findByOrderId(command.orderId())
                .orElseGet(() -> paymentRepository.saveAndFlush(
                        new Payment(command.orderId(), command.amount(), command.paymentToken()))));

        if (payment.getStatus() != PaymentStatus.PENDING) {
            log.info("Payment for order {} alreay {}; duplicates requests ignored", command.orderId(),
                    payment.getStatus());
            return;
        }

        ChargeStatus result;
        try {
            result = gateway.charge(command.orderId().toString(), payment.getAmount(), payment.getPaymentToken());
        } catch (GatewayTimeoutException e) {
            log.warn("Payment for order {} is UNKNOWN: provider didn't responde", command.orderId(), e);
            update(payment, Payment::markUnknown);
            return;
        }

        switch (result) {
            case SUCCEEDED -> update(payment, p -> {
                p.markSucceeded();
                outbox.add(p.getOrderId(), KafkaTopicConfig.PAYMENT_EVENTS, new PaymentSucceeded(p.getOrderId()));
            });
            case DECLINED -> update(payment, p -> {
                p.markFailed("Declined by payment provider");
                outbox.add(p.getOrderId(), KafkaTopicConfig.PAYMENT_EVENTS,
                        new PaymentFailed(p.getOrderId(), p.getFailureReason()));
            });
            case PENDING -> update(payment, Payment::markUnknown);
        }
    }

    public void reconcile(Payment payment) {
        Optional<ChargeStatus> result = gateway.query(payment.getOrderId().toString());
        if (result.isEmpty()) {
            resolveFailed(payment, "Payment provider has no record of the charge");
            return;
        }
        switch (result.get()) {
            case SUCCEEDED -> update(payment, p -> {
                p.resolveSucceeded();
                outbox.add(p.getOrderId(), KafkaTopicConfig.PAYMENT_EVENTS, new PaymentSucceeded(p.getOrderId()));
            });
            case DECLINED -> resolveFailed(payment, "Declined by payment provider");
            default -> log.info("Payment for order {} is still {} at the provider; will check again",
                    payment.getOrderId(), result.get());
        }
    }

    public void refundPayment(RefundPayment command) {
        Payment payment = transactionTemplate.execute(
                status -> paymentRepository.findByOrderId(command.orderId()).orElse(null));
        if (payment == null || payment.getStatus() != PaymentStatus.SUCCEEDED) {
            log.info("Payment for order {} is not refundable; refund requests ignored", command.orderId());
            return;
        }
        gateway.refund(command.orderId().toString());
        update(payment, Payment::markRefunded);
    }

    private void resolveFailed(Payment payment, String reason) {
        update(payment, p -> {
            p.resolveFailed(reason);
            outbox.add(p.getOrderId(), KafkaTopicConfig.PAYMENT_EVENTS,
                    new PaymentFailed(p.getOrderId(), p.getFailureReason()));
        });

    }

    private void update(Payment payment, Consumer<Payment> change) {
        transactionTemplate.executeWithoutResult(status -> {
            Payment current = paymentRepository.findById(payment.getId()).orElseThrow();
            change.accept(current);
            log.info("Payment for order {} moved to {}", current.getOrderId(), current.getStatus());
        });
    }

}
