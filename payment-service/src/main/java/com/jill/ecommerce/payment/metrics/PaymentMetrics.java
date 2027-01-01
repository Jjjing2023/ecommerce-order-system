package com.jill.ecommerce.payment.metrics;

import org.springframework.stereotype.Component;

import com.jill.ecommerce.payment.messaging.OutboxEventRepository;
import com.jill.ecommerce.payment.payment.PaymentRepository;
import com.jill.ecommerce.payment.payment.PaymentStatus;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

@Component
public class PaymentMetrics implements MeterBinder {

    private final PaymentRepository paymentRepository;
    private final OutboxEventRepository outboxEventRepository;

    public PaymentMetrics(PaymentRepository paymentRepository, OutboxEventRepository outboxEventRepository) {
        this.paymentRepository = paymentRepository;
        this.outboxEventRepository = outboxEventRepository;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        for (PaymentStatus status : PaymentStatus.values()) {
            Gauge.builder("payments", paymentRepository, repository -> repository.countByStatus(status))
                    .description("Number of payments in each status")
                    .tag("status", status.name())
                    .register(registry);
        }
        Gauge.builder("outbox.pending", outboxEventRepository, OutboxEventRepository::countByPublishedAtIsNull)
                .description("Outbox events not yet published to Kafka")
                .register(registry);
    }

}
