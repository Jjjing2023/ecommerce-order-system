package com.jill.ecommerce.order.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.jill.ecommerce.order.TestcontainersConfiguration;
import com.jill.ecommerce.order.inventory.InventoryClient;
import com.jill.ecommerce.order.inventory.InventoryUnavailableException;
import com.jill.ecommerce.order.inventory.ReservationRejectedException;
import com.jill.ecommerce.order.inventory.ReserveItem;
import com.jill.ecommerce.order.inventory.ReservedItem;
import com.jill.ecommerce.order.messaging.OutboxEventRepository;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OrderServiceTest {

    private static final UUID KEYBOARD = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID MOUSE = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Autowired
    OrderService orderService;

    @Autowired
    OutboxEventRepository outboxEventRepository;

    @MockitoBean
    InventoryClient inventoryClient;

    @Test
    void movesToPaymentPendingWithReservedPrices() {
        when(inventoryClient.reserve(any(), any())).thenReturn(List.of(
                new ReservedItem(KEYBOARD, 2, new BigDecimal("49.99")),
                new ReservedItem(MOUSE, 1, new BigDecimal("19.99"))));

        OrderResponse order = orderService.placeOrder(UUID.randomUUID(), "key-1", "tok_success", List.of(
                new OrderItemRequest(KEYBOARD, 2), new OrderItemRequest(MOUSE, 1)));

        assertThat(order.status()).isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(order.totalAmount()).isEqualByComparingTo("119.97");
        assertThat(order.paymentDeadline()).isAfter(Instant.now().plus(Duration.ofMinutes(14)));
        assertThat(order.items()).extracting(OrderResponse.Item::unitPrice)
                .usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .containsExactly(new BigDecimal("49.99"), new BigDecimal("19.99"));
        assertThat(order.history()).extracting(OrderResponse.StatusChange::toStatus)
                .containsExactly(OrderStatus.CREATED, OrderStatus.PAYMENT_PENDING);
        verify(inventoryClient).reserve(eq(order.id()), any());

        assertThat(outboxEventRepository.findByOrderId(order.id())).singleElement().satisfies(event -> {
            assertThat(event.getTopic()).isEqualTo("payment.commands");
            assertThat(event.getEventType()).isEqualTo("RequestPayment");
            assertThat(event.getPayload())
                    .contains(order.id().toString(), "\"amount\":119.97", "\"paymentToken\":\"tok_success\"");
        });
    }

    @Test
    void rejectsWhenInventoryRejects() {
        when(inventoryClient.reserve(any(), any()))
                .thenThrow(new ReservationRejectedException("Product " + KEYBOARD + " cannot be reserved"));

        OrderResponse order = orderService.placeOrder(UUID.randomUUID(), "key-1", "tok_success",
                List.of(new OrderItemRequest(KEYBOARD, 2)));

        assertThat(order.status()).isEqualTo(OrderStatus.REJECTED);
        assertThat(order.totalAmount()).isNull();
        assertThat(order.history()).last().satisfies(change -> {
            assertThat(change.fromStatus()).isEqualTo(OrderStatus.CREATED);
            assertThat(change.toStatus()).isEqualTo(OrderStatus.REJECTED);
            assertThat(change.reason()).isEqualTo("Product " + KEYBOARD + " cannot be reserved");
        });

        assertThat(outboxEventRepository.findByOrderId(order.id())).isEmpty();
    }

    @Test
    void staysCreatedWhenInventoryIsUnavailable() {
        when(inventoryClient.reserve(any(), any()))
                .thenThrow(new InventoryUnavailableException(new RuntimeException("timeout")));

        OrderResponse order = orderService.placeOrder(UUID.randomUUID(), "key-1", "tok_success",
                List.of(new OrderItemRequest(KEYBOARD, 2)));

        assertThat(order.status()).isEqualTo(OrderStatus.CREATED);
        assertThat(order.items()).singleElement().satisfies(item -> assertThat(item.qty()).isEqualTo(2));
    }

    @Test
    void returnsExistingOrderForRetransmittedRequest() {
        when(inventoryClient.reserve(any(), any()))
                .thenReturn(List.of(new ReservedItem(KEYBOARD, 1, new BigDecimal("49.99"))));
        UUID customerId = UUID.randomUUID();
        List<OrderItemRequest> items = List.of(new OrderItemRequest(KEYBOARD, 1));

        OrderResponse first = orderService.placeOrder(customerId, "key-1", "tok_success", items);
        OrderResponse retransmitted = orderService.placeOrder(customerId, "key-1", "tok_success", items);

        assertThat(retransmitted.id()).isEqualTo(first.id());
        verify(inventoryClient, times(1)).reserve(any(), any());
    }

    @Test
    void createsNewOrderForNewIntentionalPurchaseOfSameItems() {
        when(inventoryClient.reserve(any(), any()))
                .thenReturn(List.of(new ReservedItem(KEYBOARD, 1, new BigDecimal("49.99"))));
        UUID customerId = UUID.randomUUID();
        List<OrderItemRequest> items = List.of(new OrderItemRequest(KEYBOARD, 1));

        OrderResponse first = orderService.placeOrder(customerId, "key-1", "tok_success", items);
        OrderResponse second = orderService.placeOrder(customerId, "key-2", "tok_success", items);

        assertThat(second.id()).isNotEqualTo(first.id());
        verify(inventoryClient, times(2)).reserve(any(), any());
    }

    @Test
    void mergesDuplicateProductsBeforeReserving() {
        when(inventoryClient.reserve(any(), any()))
                .thenReturn(List.of(new ReservedItem(KEYBOARD, 3, new BigDecimal("10.00"))));

        OrderResponse order = orderService.placeOrder(UUID.randomUUID(), "key-1", "tok_success", List.of(
                new OrderItemRequest(KEYBOARD, 1), new OrderItemRequest(KEYBOARD, 2)));

        assertThat(order.items()).singleElement().satisfies(item -> assertThat(item.qty()).isEqualTo(3));
        assertThat(order.totalAmount()).isEqualByComparingTo("30.00");
        verify(inventoryClient).reserve(order.id(), List.of(new ReserveItem(KEYBOARD, 3)));
        verify(inventoryClient, never()).reserve(order.id(), List.of(new ReserveItem(KEYBOARD, 1)));
    }

    @Test
    void resumesCreatedOrderOnceInventoryIsBack() {
        when(inventoryClient.reserve(any(), any()))
                .thenThrow(new InventoryUnavailableException(new RuntimeException("Connection refused")))
                .thenReturn(List.of(new ReservedItem(KEYBOARD, 2, new BigDecimal("49.99"))));
        OrderResponse order = orderService.placeOrder(UUID.randomUUID(), "key-1", "tok_success",
                List.of(new OrderItemRequest(KEYBOARD, 2)));

        orderService.resumeCreatedOrder(order.id());

        OrderResponse resumed = orderService.getOrder(order.customerId(), order.id());
        assertThat(resumed.status()).isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(resumed.totalAmount()).isEqualByComparingTo("99.98");
        assertThat(outboxEventRepository.findByOrderId(order.id())).singleElement()
                .satisfies(event -> assertThat(event.getEventType()).isEqualTo("RequestPayment"));
    }

    @Test
    void skipsRecoveryWhenOrderIsNoLongerCreated() {
        when(inventoryClient.reserve(any(), any()))
                .thenReturn(List.of(new ReservedItem(KEYBOARD, 1, new BigDecimal("49.99"))));
        OrderResponse order = orderService.placeOrder(UUID.randomUUID(), "key-1", "tok_success",
                List.of(new OrderItemRequest(KEYBOARD, 1)));

        orderService.resumeCreatedOrder(order.id());

        verify(inventoryClient, times(1)).reserve(eq(order.id()), any());
        assertThat(orderService.getOrder(order.customerId(), order.id()).status())
                .isEqualTo(OrderStatus.PAYMENT_PENDING);
    }

}