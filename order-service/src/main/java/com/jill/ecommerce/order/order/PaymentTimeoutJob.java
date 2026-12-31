package com.jill.ecommerce.order.order;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;

public class PaymentTimeoutJob {

    static final String TIMEOUT_REASON = "Payment timed out";

    private static final Logger log = LoggerFactory.getLogger(PaymentTimeoutJob.class);

    private final OrderRepository orderRepository;
    private final OrderService orderService;

    public PaymentTimeoutJob(OrderRepository orderRepository, OrderService orderService) {
        this.orderRepository = orderRepository;
        this.orderService = orderService;
    }

    @Scheduled(fixedDelayString = "${order.payment-timeout-check-interval}")
    public void cancelExpiredOrders() {
        for (Order order : orderRepository.findTop100ByStatusAndPaymentDeadlineBeforeOrderByPaymentDeadlineAsc(
                OrderStatus.PAYMENT_PENDING, Instant.now())) {
            try {
                orderService.failPayment(order.getId(), TIMEOUT_REASON);
            } catch (OptimisticLockingFailureException e) {
                log.info("Order {} changed while timing out; it will be checked again", order.getId());
            }
        }

    }
}
