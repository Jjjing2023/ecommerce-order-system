package com.jill.ecommerce.order.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(UUID id, UUID customerId, OrderStatus status, BigDecimal totalAmount,
        Instant paymentDeadline,
        Instant createdAt, List<Item> items, List<StatusChange> history) {

    public record Item(UUID productId, int qty, BigDecimal unitPrice) {
    }

    public record StatusChange(OrderStatus fromStatus, OrderStatus toStatus, String reason, Instant at) {
    }

    public static OrderResponse from(Order order) {
        return new OrderResponse(order.getId(), order.getCustomerId(), order.getStatus(), order.getTotalAmount(),
                order.getPaymentDeadline(),
                order.getCreatedAt(), order.getItems()
                        .stream()
                        .map(item -> new Item(item.getProductId(), item.getQty(), item.getUnitPrice())).toList(),
                order.getHistory().stream()
                        .map(h -> new StatusChange(h.getFromStatus(), h.getToStatus(), h.getReason(), h.getCreatedAt()))
                        .toList());
    }
}
