package com.jill.ecommerce.order.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.jill.ecommerce.order.TestcontainersConfiguration;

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
}
