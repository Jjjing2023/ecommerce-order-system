package com.jill.ecommerce.order.order;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class CreatedOrderRecoveryJob {

    private static final Logger log = LoggerFactory.getLogger(CreatedOrderRecoveryJob.class);

    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final Duration recoveryInterval;

    public CreatedOrderRecoveryJob(OrderRepository orderRepository, OrderService orderService,
            @Value("${order.recovery-interval}") Duration recoveryInterval) {
        this.orderRepository = orderRepository;
        this.orderService = orderService;
        this.recoveryInterval = recoveryInterval;
    }

    @Scheduled(fixedDelayString = "${order.recovery-interval}", initialDelayString = "${order.recovery-interval}")
    public void resumeStuckOrders() {
        Instant createdBefore = Instant.now().minus(recoveryInterval);
        for (Order order : orderRepository.findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(OrderStatus.CREATED,
                createdBefore)) {
            try {
                orderService.resumeCreatedOrder(order.getId());
            } catch (RuntimeException e) {
                log.warn("Recovery of order {} failed; it will be retried", order.getId(), e);
            }
        }

    }

}
