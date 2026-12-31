package com.jill.ecommerce.order.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.jill.ecommerce.order.TestcontainersConfiguration;
import com.jill.ecommerce.order.inventory.InventoryClient;
import com.jill.ecommerce.order.inventory.ReservedItem;
import com.jill.ecommerce.order.messaging.OutboxEvent;
import com.jill.ecommerce.order.messaging.OutboxEventRepository;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OrderPaymentResultTest {

    private static final UUID KEYBOARD = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired
    OrderService orderService;

    @Autowired
    OutboxEventRepository outboxEventRepository;

    @MockitoBean
    InventoryClient inventoryClient;

    @Test
    void completesOrderAndConfirmsReservationWhenPaymentSucceeds() {
        OrderResponse order = placePendingOrder();

        orderService.completePayment(order.id());

        OrderResponse completed = orderService.getOrder(order.customerId(), order.id());
        assertThat(completed.status()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(outboxEventRepository.findByOrderId(order.id())).extracting(OutboxEvent::getEventType)
                .containsExactlyInAnyOrder("RequestPayment", "ConfirmReservation");
    }

    @Test
    void cancelsOrderAndReleasesReservationWhenPaymentFails() {
        OrderResponse order = placePendingOrder();

        orderService.failPayment(order.id(), "Declined by payment provider");

        OrderResponse cancelled = orderService.getOrder(order.customerId(), order.id());
        assertThat(cancelled.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(cancelled.history()).last().satisfies(
                change -> assertThat(change.reason()).isEqualTo("Declined by payment provider"));
        assertThat(outboxEventRepository.findByOrderId(order.id())).extracting(OutboxEvent::getEventType)
                .containsExactlyInAnyOrder("RequestPayment", "ReleaseReservation");
    }

    @Test
    void ignoresPaymentResultWhenOrderIsNoLongerPending() {
        OrderResponse order = placePendingOrder();
        orderService.completePayment(order.id());

        orderService.completePayment(order.id());
        orderService.failPayment(order.id(), "Late failure");

        assertThat(orderService.getOrder(order.customerId(), order.id()).status())
                .isEqualTo(OrderStatus.COMPLETED);
        assertThat(outboxEventRepository.findByOrderId(order.id())).hasSize(2);
    }

    @Test
    void refundsLatePaymentWhenOrderIsAlreadyCancelled() {
        OrderResponse order = placePendingOrder();
        orderService.failPayment(order.id(), "Payment timed out");

        orderService.completePayment(order.id());

        assertThat(orderService.getOrder(order.customerId(), order.id()).status())
                .isEqualTo(OrderStatus.CANCELLED);
        assertThat(outboxEventRepository.findByOrderId(order.id())).extracting(OutboxEvent::getEventType)
                .containsExactlyInAnyOrder("RequestPayment", "ReleaseReservation", "RefundPayment");
    }

    private OrderResponse placePendingOrder() {
        when(inventoryClient.reserve(any(), any()))
                .thenReturn(List.of(new ReservedItem(KEYBOARD, 1, new BigDecimal("49.99"))));
        return orderService.placeOrder(UUID.randomUUID(), "key-1", "tok_success",
                List.of(new OrderItemRequest(KEYBOARD, 1)));
    }
}