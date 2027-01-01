package com.jill.ecommerce.order.metrics;

import org.springframework.stereotype.Component;

import com.jill.ecommerce.order.messaging.OutboxEventRepository;
import com.jill.ecommerce.order.order.OrderRepository;
import com.jill.ecommerce.order.order.OrderStatus;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

@Component
public class OrderMetrics implements MeterBinder {

    private final OrderRepository orderRepository;
    private final OutboxEventRepository outboxEventRepository;

    public OrderMetrics(OrderRepository orderRepository, OutboxEventRepository outboxEventRepository) {
        this.orderRepository = orderRepository;
        this.outboxEventRepository = outboxEventRepository;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        for (OrderStatus status : OrderStatus.values()) {
            Gauge.builder("orders", orderRepository, repository -> repository.countByStatus(status))
                    .description("Number of orders in each status")
                    .tag("status", status.name())
                    .register(registry);
        }
        Gauge.builder("outbox.pending", outboxEventRepository, OutboxEventRepository::countByPublishedAtIsNull)
                .description("Outbox events not yet published to kafka")
                .register(registry);
    }

}
