package com.jill.ecommerce.order.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import com.jill.ecommerce.order.messaging.OutboxEventRepository;
import com.jill.ecommerce.order.order.OrderRepository;
import com.jill.ecommerce.order.order.OrderStatus;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

public class OrderMetricsTest {

    @Test
    void reportsOrderCountPerStatusAndPendingOutboxEvents() {
        OrderRepository orderRepository = mock(OrderRepository.class);
        OutboxEventRepository outboxEventRepository = mock(OutboxEventRepository.class);
        when(orderRepository.countByStatus(OrderStatus.COMPLETED)).thenReturn(5L);
        when(orderRepository.countByStatus(OrderStatus.CANCELLED)).thenReturn(2L);
        when(outboxEventRepository.countByPublishedAtIsNull()).thenReturn(3L);
        MeterRegistry registry = new SimpleMeterRegistry();

        new OrderMetrics(orderRepository, outboxEventRepository).bindTo(registry);

        assertThat(registry.get("orders").tag("status", "COMPLETED").gauge().value()).isEqualTo(5);
        assertThat(registry.get("orders").tag("status", "CANCELLED").gauge().value()).isEqualTo(2);
        assertThat(registry.get("orders").tag("status", "CREATED").gauge().value()).isZero();
        assertThat(registry.get("outbox.pending").gauge().value()).isEqualTo(3);

    }
}
