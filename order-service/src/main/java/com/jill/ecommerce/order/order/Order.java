package com.jill.ecommerce.order.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.jill.ecommerce.order.inventory.ReservedItem;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID customerId;

    private String idempotencyKey;

    private String paymentToken;

    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    private BigDecimal totalAmount;

    private Instant paymentDeadline;

    @Version
    private long version;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    private List<OrderItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    @OrderBy("createdAt ASC")
    private List<OrderStatusHistory> history = new ArrayList<>();

    public Order(UUID customerId, String idempotencyKey, String paymentToken) {
        this.customerId = customerId;
        this.idempotencyKey = idempotencyKey;
        this.paymentToken = paymentToken;
        this.status = OrderStatus.CREATED;
        history.add(new OrderStatusHistory(this, null, OrderStatus.CREATED, "Order created"));
    }

    public void addItem(UUID productId, int qty) {
        items.add(new OrderItem(this, productId, qty));
    }

    public void markPaymentPending(List<ReservedItem> reservedItems, Instant paymentDeadline) {
        Map<UUID, ReservedItem> reservedByProductId = reservedItems.stream()
                .collect(Collectors.toMap(ReservedItem::productId, Function.identity()));
        BigDecimal total = BigDecimal.ZERO;
        for (OrderItem item : items) {
            ReservedItem reserved = reservedByProductId.get(item.getProductId());
            if (reserved == null) {
                throw new IllegalStateException("Product " + item.getProductId() + " missing from reservation");
            }
            item.setUnitPrice(reserved.unitPrice());
            total = total.add(reserved.unitPrice().multiply(BigDecimal.valueOf(item.getQty())));
        }
        this.totalAmount = total;
        this.paymentDeadline = paymentDeadline;
        transitionTo(OrderStatus.CREATED, OrderStatus.PAYMENT_PENDING, "Inventory reserved");
    }

    public void reject(String reason) {
        transitionTo(OrderStatus.CREATED, OrderStatus.REJECTED, reason);
    }

    public void complete() {
        transitionTo(OrderStatus.PAYMENT_PENDING, OrderStatus.COMPLETED, "Payment succeeded");
    }

    public void cancel(String reason) {
        transitionTo(OrderStatus.PAYMENT_PENDING, OrderStatus.CANCELLED, reason);
    }

    private void transitionTo(OrderStatus expected, OrderStatus target, String reason) {
        if (status != expected) {
            throw new IllegalStateException("Cannot move order " + id + " from " + status + " to " + target);
        }
        history.add(new OrderStatusHistory(this, status, target, reason));
        this.status = target;
    }

    public List<OrderItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public List<OrderStatusHistory> getHistory() {
        return Collections.unmodifiableList(history);
    }
}
