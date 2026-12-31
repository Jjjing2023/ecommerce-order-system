package com.jill.ecommerce.order.order;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

class PaymentTimeoutJobTest {

    OrderRepository orderRepository = mock(OrderRepository.class);
    OrderService orderService = mock(OrderService.class);
    PaymentTimeoutJob job = new PaymentTimeoutJob(orderRepository, orderService);

    @Test
    void cancelsEveryExpiredOrderEvenIfOneChangesConcurrently() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        List<Order> expired = List.of(orderWithId(firstId), orderWithId(secondId));
        when(orderRepository.findTop100ByStatusAndPaymentDeadlineBeforeOrderByPaymentDeadlineAsc(
                eq(OrderStatus.PAYMENT_PENDING), any()))
                .thenReturn(expired);
        doThrow(new OptimisticLockingFailureException("Order changed"))
                .when(orderService).failPayment(firstId, "Payment timed out");

        job.cancelExpiredOrders();

        verify(orderService).failPayment(firstId, "Payment timed out");
        verify(orderService).failPayment(secondId, "Payment timed out");
    }

    private static Order orderWithId(UUID id) {
        Order order = mock(Order.class);
        when(order.getId()).thenReturn(id);
        return order;
    }
}
