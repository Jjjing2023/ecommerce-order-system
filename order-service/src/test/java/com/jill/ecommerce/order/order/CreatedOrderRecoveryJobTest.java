package com.jill.ecommerce.order.order;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class CreatedOrderRecoveryJobTest {

    OrderRepository orderRepository = mock(OrderRepository.class);
    OrderService orderService = mock(OrderService.class);
    CreatedOrderRecoveryJob job = new CreatedOrderRecoveryJob(orderRepository, orderService, Duration.ofSeconds(30));

    @Test
    void resumesEveryStuckOrderEvenIfOneFails() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        List<Order> stuck = List.of(orderWithId(firstId), orderWithId(secondId));
        when(orderRepository.findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(eq(OrderStatus.CREATED), any()))
                .thenReturn(stuck);
        doThrow(new IllegalStateException("Order changed")).when(orderService).resumeCreatedOrder(firstId);

        job.resumeStuckOrders();

        verify(orderService).resumeCreatedOrder(firstId);
        verify(orderService).resumeCreatedOrder(secondId);
    }

    private static Order orderWithId(UUID id) {
        Order order = mock(Order.class);
        when(order.getId()).thenReturn(id);
        return order;
    }
}
