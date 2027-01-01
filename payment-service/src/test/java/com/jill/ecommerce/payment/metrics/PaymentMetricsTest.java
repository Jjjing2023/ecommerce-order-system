package com.jill.ecommerce.payment.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import com.jill.ecommerce.payment.messaging.OutboxEventRepository;
import com.jill.ecommerce.payment.payment.PaymentRepository;
import com.jill.ecommerce.payment.payment.PaymentStatus;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

public class PaymentMetricsTest {

    @Test
    void reportsPaymentCountPerStatusAndPendingOutboxEvents() {
        PaymentRepository paymentRepository = mock(PaymentRepository.class);
        OutboxEventRepository outboxEventRepository = mock(OutboxEventRepository.class);
        when(paymentRepository.countByStatus(PaymentStatus.SUCCEEDED)).thenReturn(4L);
        when(paymentRepository.countByStatus(PaymentStatus.UNKNOWN)).thenReturn(1L);
        when(outboxEventRepository.countByPublishedAtIsNull()).thenReturn(2L);
        MeterRegistry registry = new SimpleMeterRegistry();

        new PaymentMetrics(paymentRepository, outboxEventRepository).bindTo(registry);

        assertThat(registry.get("payments").tag("status", "SUCCEEDED").gauge().value()).isEqualTo(4);
        assertThat(registry.get("payments").tag("status", "UNKNOWN").gauge().value()).isEqualTo(1);
        assertThat(registry.get("payments").tag("status", "FAILED").gauge().value()).isZero();
        assertThat(registry.get("outbox.pending").gauge().value()).isEqualTo(2);
    }

}
