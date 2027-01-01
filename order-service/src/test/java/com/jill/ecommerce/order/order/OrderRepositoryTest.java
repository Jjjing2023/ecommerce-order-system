package com.jill.ecommerce.order.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.jill.ecommerce.order.TestcontainersConfiguration;
import com.jill.ecommerce.order.inventory.ReservedItem;

import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class OrderRepositoryTest {
    @Autowired
    OrderRepository orderRepository;

    @Autowired
    EntityManager entityManager;

    @Test
    void savesOrderWithItemsAndHistoryAndFindsItByIdempotencyKey() {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order order = new Order(customerId, "key-1", "tok_success");
        order.addItem(productId, 2);
        orderRepository.saveAndFlush(order);
        entityManager.clear();

        Order found = orderRepository.findByCustomerIdAndIdempotencyKey(customerId, "key-1").orElseThrow();

        assertThat(found.getStatus()).isEqualTo(OrderStatus.CREATED);
        assertThat(found.getTotalAmount()).isNull();
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getItems()).singleElement().satisfies(item -> {
            assertThat(item.getProductId()).isEqualTo(productId);
            assertThat(item.getId().getOrderId()).isEqualTo(found.getId());
            assertThat(item.getQty()).isEqualTo(2);
            assertThat(item.getUnitPrice()).isNull();
        });
        assertThat(found.getHistory()).singleElement().satisfies(entry -> {
            assertThat(entry.getFromStatus()).isNull();
            assertThat(entry.getToStatus()).isEqualTo(OrderStatus.CREATED);
            assertThat(entry.getReason()).isEqualTo("Order created");
        });
    }

    @Test
    void findByIdempotencyKeyIsScopedToCustomer() {
        orderRepository.saveAndFlush(new Order(UUID.randomUUID(), "key-1", "tok_success"));

        assertThat(orderRepository.findByCustomerIdAndIdempotencyKey(UUID.randomUUID(), "key-1")).isEmpty();
    }

    @Test
    void findsOnlyPendingOrdersPastTheirPaymentDeadline() {
        Instant now = Instant.now();
        Order expired = orderRepository.saveAndFlush(pendingOrder(now.minusSeconds(60)));
        Order notYetDue = orderRepository.saveAndFlush(pendingOrder(now.plusSeconds(60)));
        Order created = orderRepository.saveAndFlush(new Order(UUID.randomUUID(), "key-1", "tok_success"));

        List<Order> found = orderRepository
                .findTop100ByStatusAndPaymentDeadlineBeforeOrderByPaymentDeadlineAsc(OrderStatus.PAYMENT_PENDING, now);

        assertThat(found).extracting(Order::getId)
                .contains(expired.getId())
                .doesNotContain(notYetDue.getId(), created.getId());
    }

    @Test
    void findsOnlyCreatedOrdersOlderThanTheCutoff() {
        Order created = orderRepository.saveAndFlush(new Order(UUID.randomUUID(), "key-1", "tok_success"));
        Order pending = orderRepository.saveAndFlush(pendingOrder(Instant.now().plusSeconds(60)));

        List<Order> found = orderRepository.findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(
                OrderStatus.CREATED, Instant.now().plusSeconds(1));
        List<Order> foundBeforeCreation = orderRepository.findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(
                OrderStatus.CREATED, Instant.now().minusSeconds(60));

        assertThat(found).extracting(Order::getId).contains(created.getId()).doesNotContain(pending.getId());
        assertThat(foundBeforeCreation).extracting(Order::getId).doesNotContain(created.getId());
    }

    private static Order pendingOrder(Instant paymentDeadline) {
        UUID productId = UUID.randomUUID();
        Order order = new Order(UUID.randomUUID(), "key-1", "tok_success");
        order.addItem(productId, 1);
        order.markPaymentPending(List.of(new ReservedItem(productId, 1, new BigDecimal("49.99"))), paymentDeadline);
        return order;
    }
}
